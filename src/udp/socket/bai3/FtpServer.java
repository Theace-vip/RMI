package udp.socket.bai3;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import udp.socket.common.AppException;
import udp.socket.common.ApprovalProtocol;
import udp.socket.common.ApprovalUdpServer;
import udp.socket.common.UdpText;
import udp.socket.common.UdpWorkerServer;

/**
 * Server FTP mô phỏng trên UDP (Bài 3) có duyệt của người vận hành.
 *
 * - LIST_REQ, UPLOAD_START, DOWNLOAD_OPEN gửi trong khung yêu cầu chờ duyệt.
 * - Sau khi duyệt: LIST trả danh sách; UPLOAD_START cấp mã phiên; DOWNLOAD_OPEN
 *   cấp mã token gắn với địa chỉ client. Các khối dữ liệu (UPLOAD_CHUNK,
 *   DOWNLOAD_CHUNK_REQ) và UPLOAD_ABORT đi trực tiếp nhưng chỉ được phục vụ khi
 *   khớp mã phiên/token đã được duyệt, nên không cần duyệt lại từng khối.
 * - Tệp tải lên chỉ được ghi chính thức khi nhận đủ mọi byte; tải xuống đọc
 *   theo từng khối 8 KB.
 */
public final class FtpServer extends ApprovalUdpServer<FtpServer.FtpJob> {

    public interface Listener extends UdpWorkerServer.Listener {
        default void onFilesChanged() {
        }
    }

    public static final String ACTION_LIST = "Xem danh sách tệp";
    public static final String ACTION_UPLOAD_PREFIX = "Tải lên tệp ";
    public static final String ACTION_DOWNLOAD_PREFIX = "Tải xuống tệp ";

    public sealed interface FtpJob permits ListJob, UploadJob, DownloadJob {
    }

    public record ListJob(SocketAddress client) implements FtpJob {
    }

    public record UploadJob(SocketAddress client, int transferId, String fileName, long fileSize)
            implements FtpJob {
    }

    public record DownloadJob(SocketAddress client, String fileName, long fileSize) implements FtpJob {
    }

    private final Path root;
    private final Listener ftpListener;
    private final ConcurrentHashMap<UploadKey, UploadSession> uploads = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, DownloadGrant> grants = new ConcurrentHashMap<>();
    private volatile ScheduledExecutorService cleaner;
    private volatile boolean closed;

    public FtpServer(InetAddress bindAddress, Path root, int port, int workerCount, Listener listener) {
        super(bindAddress, port, workerCount, Objects.requireNonNull(listener, "listener"));
        this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
        this.ftpListener = listener;
    }

    public Path getRoot() {
        return root;
    }

    @Override
    public synchronized void start() throws IOException {
        if (closed) {
            throw new IOException("Server đã dừng và không thể khởi động lại. Hãy tạo server mới.");
        }
        Files.createDirectories(root);
        if (!Files.isDirectory(root)) {
            throw new IOException("Đường dẫn lưu tệp không phải là thư mục: " + root);
        }
        if (!Files.isWritable(root)) {
            throw new IOException("Không có quyền ghi vào thư mục: " + root);
        }

        super.start();

        ScheduledExecutorService newCleaner = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "ftp-cleaner-" + getPort());
            thread.setDaemon(true);
            return thread;
        });
        cleaner = newCleaner;
        newCleaner.scheduleWithFixedDelay(this::cleanupIdleSessions, 15, 15, TimeUnit.SECONDS);
        log("Thư mục lưu tệp: " + root);
    }

    @Override
    public synchronized void close() {
        closed = true;
        ScheduledExecutorService oldCleaner = cleaner;
        cleaner = null;
        if (oldCleaner != null) {
            oldCleaner.shutdownNow();
        }
        super.close();
        cleanupAllUploads();
        grants.clear();
    }

    // ------------------------------------------------------------------ dispatch

    /**
     * Gói bắt đầu bằng 0x41 là yêu cầu chờ duyệt; các gói loại 5, 6, 9 là thao tác
     * trực tiếp trên phiên/token đã được duyệt.
     */
    @Override
    protected void handleRequest(byte[] request, SocketAddress client, DatagramSocket serverSocket) {
        if (ApprovalProtocol.isRequest(request)) {
            super.handleRequest(request, client, serverSocket);
            return;
        }
        int type = FtpProtocol.typeOf(request);
        switch (type) {
            case FtpProtocol.TYPE_UPLOAD_CHUNK -> onUploadChunk(request, client);
            case FtpProtocol.TYPE_UPLOAD_ABORT -> onUploadAbort(request, client);
            case FtpProtocol.TYPE_DOWNLOAD_CHUNK_REQ -> onDownloadChunk(request, client);
            default -> log("Bỏ qua gói tin FTP loại " + type + " gửi trực tiếp từ " + describeClient(client)
                    + ". Thao tác này phải gửi dưới dạng yêu cầu chờ server duyệt.");
        }
    }

    // ------------------------------------------------------------------ describe / execute (duyệt)

    @Override
    protected JobSpec<FtpJob> describeJob(ApprovalProtocol.Request request, SocketAddress client)
            throws AppException {
        byte[] payload = request.payload();
        int type = FtpProtocol.typeOf(payload);
        switch (type) {
            case FtpProtocol.TYPE_LIST_REQ -> {
                FtpProtocol.decodeListRequest(payload);
                return new JobSpec<>(ACTION_LIST, "Liệt kê tệp trong thư mục server", new ListJob(client));
            }
            case FtpProtocol.TYPE_UPLOAD_START -> {
                FtpProtocol.UploadStart start = FtpProtocol.decodeUploadStart(payload);
                validateUploadStart(start);
                return new JobSpec<>(ACTION_UPLOAD_PREFIX + "\"" + start.fileName() + "\"",
                        "Tệp: " + start.fileName() + " · " + FtpProtocol.formatSize(start.fileSize())
                                + " · mã phiên " + start.transferId(),
                        new UploadJob(client, start.transferId(), start.fileName(), start.fileSize()));
            }
            case FtpProtocol.TYPE_DOWNLOAD_OPEN -> {
                FtpProtocol.DownloadOpen open = FtpProtocol.decodeDownloadOpen(payload);
                Path file = resolveFile(open.fileName());
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    throw new AppException("Không tìm thấy tệp \"" + open.fileName() + "\" trên server.");
                }
                long fileSize;
                try {
                    fileSize = Files.size(file);
                } catch (IOException e) {
                    throw new AppException("Không đọc được thông tin tệp: " + UdpText.errorMessage(e));
                }
                if (fileSize > FtpProtocol.MAX_FILE_SIZE) {
                    throw new AppException("Tệp vượt quá giới hạn "
                            + FtpProtocol.formatSize(FtpProtocol.MAX_FILE_SIZE) + ".");
                }
                return new JobSpec<>(ACTION_DOWNLOAD_PREFIX + "\"" + open.fileName() + "\"",
                        "Tệp: " + open.fileName() + " · " + FtpProtocol.formatSize(fileSize),
                        new DownloadJob(client, open.fileName(), fileSize));
            }
            default -> throw new AppException("Yêu cầu FTP không thuộc loại được phép gửi duyệt.");
        }
    }

    @Override
    protected byte[] executeApproved(FtpJob job) throws AppException {
        if (job instanceof ListJob listJob) {
            return handleList(listJob.client());
        }
        if (job instanceof UploadJob uploadJob) {
            return handleUploadStart(uploadJob);
        }
        if (job instanceof DownloadJob downloadJob) {
            return handleDownloadOpen(downloadJob);
        }
        throw new AppException("Loại yêu cầu FTP không hỗ trợ.");
    }

    private static void validateUploadStart(FtpProtocol.UploadStart request) throws AppException {
        if (request.transferId() <= 0) {
            throw new AppException("Mã phiên tải lên phải là số dương.");
        }
        FtpProtocol.requireValidFileName(request.fileName());
        if (request.fileSize() < 0) {
            throw new AppException("Kích thước tệp không được âm.");
        }
        if (request.fileSize() > FtpProtocol.MAX_FILE_SIZE) {
            throw new AppException("Tệp vượt quá giới hạn "
                    + FtpProtocol.formatSize(FtpProtocol.MAX_FILE_SIZE) + ".");
        }
    }

    private Path resolveFile(String fileName) throws AppException {
        String nameError = FtpProtocol.checkFileName(fileName);
        if (nameError != null) {
            throw new AppException(nameError);
        }
        Path file = root.resolve(fileName).normalize();
        if (!root.equals(file.getParent())) {
            throw new AppException("Tên tệp không hợp lệ.");
        }
        return file;
    }

    // ------------------------------------------------------------------ LIST (đã duyệt)

    private byte[] handleList(SocketAddress client) throws AppException {
        try {
            if (!Files.isDirectory(root)) {
                throw new IOException("Thư mục lưu tệp không tồn tại.");
            }
            List<Path> paths;
            try (Stream<Path> stream = Files.list(root)) {
                paths = stream
                        .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        .filter(path -> FtpProtocol.checkFileName(path.getFileName().toString()) == null)
                        .sorted(Comparator.comparing(path -> path.getFileName().toString(),
                                String.CASE_INSENSITIVE_ORDER))
                        .limit(FtpProtocol.MAX_LIST_FILES + 1L)
                        .toList();
            }

            boolean truncated = paths.size() > FtpProtocol.MAX_LIST_FILES;
            List<Path> limited = truncated ? paths.subList(0, FtpProtocol.MAX_LIST_FILES) : paths;
            StringBuilder text = new StringBuilder();
            int byteCount = 0;
            int included = 0;
            for (Path path : limited) {
                String name = path.getFileName().toString();
                long size = Files.size(path);
                String line = name + "\t" + size + "\n";
                int lineBytes = line.getBytes(StandardCharsets.UTF_8).length;
                if (byteCount + lineBytes > FtpProtocol.MAX_LIST_TEXT_BYTES) {
                    truncated = true;
                    break;
                }
                text.append(line);
                byteCount += lineBytes;
                included++;
            }
            if (included < paths.size()) {
                truncated = true;
            }
            log("Đã gửi danh sách tệp (" + included + " tệp"
                    + (truncated ? ", đã giới hạn" : "") + ") tới " + describeClient(client) + ".");
            return FtpProtocol.encodeListResponse(FtpProtocol.STATUS_OK, text.toString());
        } catch (IOException e) {
            throw new AppException("Không đọc được danh sách tệp: " + UdpText.errorMessage(e));
        }
    }

    // ------------------------------------------------------------------ UPLOAD (mở phiên sau khi duyệt)

    private byte[] handleUploadStart(UploadJob job) throws AppException {
        FtpProtocol.UploadStart request = new FtpProtocol.UploadStart(job.transferId(), job.fileName(),
                job.fileSize());
        int transferId = request.transferId();

        UploadKey key = new UploadKey(job.client(), transferId);
        UploadSession session = uploads.get(key);
        boolean fresh = false;
        if (session == null) {
            UploadSession candidate = openNewSession(key, request);
            UploadSession raced = uploads.putIfAbsent(key, candidate);
            if (raced == null) {
                session = candidate;
                fresh = true;
            } else {
                closeQuietly(candidate.file);
                deleteQuietly(candidate.temp);
                session = raced;
            }
        }

        synchronized (session) {
            if (session.aborted) {
                throw new AppException("Phiên tải lên đã bị hủy. Hãy bắt đầu lại với mã phiên mới.");
            }
            if (!session.fileName.equals(request.fileName()) || session.fileSize != request.fileSize()) {
                throw new AppException("Mã phiên này đã được dùng cho tệp khác.");
            }
            session.lastActivity = System.currentTimeMillis();
            if (session.completed) {
                return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK, session.nextOffset,
                        "Tệp đã được nhận đủ trước đó.");
            }
            if (fresh) {
                log("Bắt đầu nhận tệp \"" + session.fileName + "\" ("
                        + FtpProtocol.formatSize(session.fileSize) + ") từ " + describeClient(job.client()));
            }
            if (session.fileSize == 0) {
                try {
                    finishSession(session);
                } catch (IOException e) {
                    abortSession(session, "lỗi lưu tệp: " + UdpText.errorMessage(e));
                    throw new AppException("Không lưu được tệp trên server: " + UdpText.errorMessage(e));
                }
                return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK, 0,
                        "Đã nhận tệp rỗng.");
            }
            return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK, 0, "");
        }
    }

    private void onUploadChunk(byte[] request, SocketAddress client) {
        int transferId = 0;
        byte[] response;
        try {
            FtpProtocol.UploadChunk parsed = FtpProtocol.decodeUploadChunk(request);
            transferId = parsed.transferId();
            response = handleUploadChunk(parsed, client);
        } catch (AppException e) {
            String message = safeMessage(e.getMessage());
            log("Lỗi khối tải lên từ " + describeClient(client) + ": " + message);
            response = uploadError(transferId, 0, message);
        }
        sendToClient(client, response);
    }

    private byte[] handleUploadChunk(FtpProtocol.UploadChunk request, SocketAddress client)
            throws AppException {
        int transferId = request.transferId();
        if (transferId <= 0) {
            throw new AppException("Mã phiên tải lên phải là số dương.");
        }
        UploadKey key = new UploadKey(client, transferId);
        UploadSession session = uploads.get(key);
        if (session == null) {
            throw new AppException("Không tìm thấy phiên tải lên đã được duyệt. Hãy gửi yêu cầu tải lên và chờ "
                    + "server duyệt.");
        }

        synchronized (session) {
            if (session.aborted) {
                throw new AppException("Phiên tải lên đã bị hủy.");
            }
            session.lastActivity = System.currentTimeMillis();
            if (session.completed) {
                return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK, session.nextOffset,
                        "Tệp đã được nhận đủ trước đó.");
            }

            long offset = request.offset();
            byte[] data = request.data();
            if (offset < 0) {
                throw new AppException("Vị trí khối dữ liệu không hợp lệ.");
            }
            if (offset < session.nextOffset) {
                return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK, session.nextOffset,
                        "Khối dữ liệu đã được nhận trước đó.");
            }
            if (offset > session.nextOffset) {
                return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_ERROR,
                        session.nextOffset,
                        "Sai thứ tự khối dữ liệu. Server đang chờ vị trí " + session.nextOffset + ".");
            }
            long remaining = session.fileSize - session.nextOffset;
            if (data.length > remaining) {
                return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_ERROR,
                        session.nextOffset,
                        "Khối dữ liệu vượt quá kích thước tệp đã khai báo.");
            }

            try {
                session.file.seek(session.nextOffset);
                session.file.write(data);
                session.nextOffset += data.length;
                if (session.nextOffset == session.fileSize) {
                    finishSession(session);
                    return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK,
                            session.nextOffset, "Đã nhận đủ tệp.");
                }
                return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK,
                        session.nextOffset, "");
            } catch (IOException e) {
                String detail = UdpText.errorMessage(e);
                abortSession(session, "lỗi ghi tệp: " + detail);
                throw new AppException("Không ghi được tệp lên server: " + detail);
            }
        }
    }

    private void onUploadAbort(byte[] request, SocketAddress client) {
        int transferId = 0;
        byte[] response;
        try {
            FtpProtocol.UploadAbort parsed = FtpProtocol.decodeUploadAbort(request);
            transferId = parsed.transferId();
            response = handleUploadAbort(parsed, client);
        } catch (AppException e) {
            String message = safeMessage(e.getMessage());
            log("Lỗi hủy tải lên từ " + describeClient(client) + ": " + message);
            response = uploadError(transferId, 0, message);
        }
        sendToClient(client, response);
    }

    private byte[] handleUploadAbort(FtpProtocol.UploadAbort request, SocketAddress client)
            throws AppException {
        int transferId = request.transferId();
        if (transferId <= 0) {
            throw new AppException("Mã phiên tải lên phải là số dương.");
        }
        UploadKey key = new UploadKey(client, transferId);
        UploadSession session = uploads.get(key);
        if (session == null) {
            return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK, 0,
                    "Phiên tải lên không còn tồn tại.");
        }
        synchronized (session) {
            if (session.completed) {
                uploads.remove(key, session);
                return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK, session.nextOffset,
                        "Phiên tải lên đã hoàn tất.");
            }
            if (!session.aborted) {
                abortSession(session, "client yêu cầu hủy");
            }
            return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_OK, 0,
                    "Đã hủy phiên tải lên.");
        }
    }

    private UploadSession openNewSession(UploadKey key, FtpProtocol.UploadStart request) throws AppException {
        Path temp = null;
        RandomAccessFile file = null;
        try {
            Files.createDirectories(root);
            temp = root.resolve(".upload-" + UUID.randomUUID() + ".part").normalize();
            if (!root.equals(temp.getParent())) {
                throw new IOException("Đường dẫn tệp tạm không hợp lệ.");
            }
            file = new RandomAccessFile(temp.toFile(), "rw");
            file.setLength(0);
            Path target = root.resolve(request.fileName()).normalize();
            if (!root.equals(target.getParent())) {
                throw new IOException("Đường dẫn tệp đích không hợp lệ.");
            }
            return new UploadSession(key, request.fileName(), target, temp,
                    request.fileSize(), file);
        } catch (IOException e) {
            closeQuietly(file);
            deleteQuietly(temp);
            throw new AppException("Không tạo được tệp tạm trên server: " + UdpText.errorMessage(e));
        }
    }

    private void finishSession(UploadSession session) throws IOException {
        session.file.close();
        try {
            Files.move(session.temp, session.target, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(session.temp, session.target, StandardCopyOption.REPLACE_EXISTING);
        }
        session.completed = true;
        session.nextOffset = session.fileSize;
        session.lastActivity = System.currentTimeMillis();
        log("Đã nhận xong tệp \"" + session.fileName + "\" ("
                + FtpProtocol.formatSize(session.fileSize) + ") từ "
                + describeClient(session.key.client()) + " → " + session.target);
        ftpListener.onFilesChanged();
    }

    /**
     * Hủy một phiên tải lên và xóa tệp tạm. Hàm phải được gọi khi đang giữ khóa
     * của {@code session}.
     */
    private void abortSession(UploadSession session, String reason) {
        session.aborted = true;
        uploads.remove(session.key, session);
        closeQuietly(session.file);
        deleteQuietly(session.temp);
        if (reason != null) {
            log("Đã hủy phiên tải lên \"" + session.fileName + "\" từ "
                    + describeClient(session.key.client()) + ": " + reason);
        }
    }

    // ------------------------------------------------------------------ DOWNLOAD (cấp token sau khi duyệt)

    private byte[] handleDownloadOpen(DownloadJob job) throws AppException {
        Path file = resolveFile(job.fileName());
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new AppException("Không tìm thấy tệp \"" + job.fileName() + "\" trên server.");
        }
        long fileSize;
        try {
            fileSize = Files.size(file);
        } catch (IOException e) {
            throw new AppException("Không đọc được thông tin tệp: " + UdpText.errorMessage(e));
        }
        String token = UUID.randomUUID().toString();
        grants.put(token, new DownloadGrant(job.client(), job.fileName(), fileSize,
                System.currentTimeMillis()));
        log("Cấp quyền tải xuống \"" + job.fileName() + "\" (" + FtpProtocol.formatSize(fileSize)
                + ") cho " + describeClient(job.client()));
        return FtpProtocol.encodeDownloadOpenResponse(FtpProtocol.STATUS_OK, token, fileSize, "");
    }

    private void onDownloadChunk(byte[] request, SocketAddress client) {
        byte[] response;
        try {
            FtpProtocol.DownloadChunkRequest parsed = FtpProtocol.decodeDownloadChunkRequest(request);
            response = handleDownloadChunk(parsed, client);
        } catch (AppException e) {
            String message = safeMessage(e.getMessage());
            log("Lỗi khối tải xuống từ " + describeClient(client) + ": " + message);
            response = downloadError(0, 0, message);
        }
        sendToClient(client, response);
    }

    private byte[] handleDownloadChunk(FtpProtocol.DownloadChunkRequest request, SocketAddress client)
            throws AppException {
        DownloadGrant grant = grants.get(request.token());
        if (grant == null) {
            throw new AppException("Mã token tải xuống không hợp lệ hoặc đã hết hạn. "
                    + "Hãy gửi yêu cầu tải xuống và chờ server duyệt lại.");
        }
        if (!grant.client.equals(client)) {
            throw new AppException("Mã token tải xuống không thuộc về địa chỉ client này.");
        }
        synchronized (grant) {
            grant.lastActivity = System.currentTimeMillis();
            if (request.offset() < 0) {
                throw new AppException("Vị trí đọc không được âm.");
            }
            if (request.maxLength() < 1 || request.maxLength() > FtpProtocol.MAX_CHUNK_SIZE) {
                throw new AppException("Độ dài mỗi lần đọc phải nằm trong khoảng 1 đến "
                        + FtpProtocol.MAX_CHUNK_SIZE + " byte.");
            }
            Path file = resolveFile(grant.fileName);
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                throw new AppException("Không tìm thấy tệp \"" + grant.fileName + "\" trên server.");
            }
            long fileSize;
            try {
                fileSize = Files.size(file);
            } catch (IOException e) {
                throw new AppException("Không đọc được thông tin tệp: " + UdpText.errorMessage(e));
            }
            if (request.offset() > fileSize) {
                throw new AppException("Vị trí đọc " + request.offset()
                        + " vượt quá kích thước tệp (" + fileSize + " byte).");
            }

            int toRead = (int) Math.min(Math.min((long) request.maxLength(), FtpProtocol.MAX_CHUNK_SIZE),
                    fileSize - request.offset());
            byte[] data = new byte[toRead];
            if (toRead > 0) {
                try (RandomAccessFile input = new RandomAccessFile(file.toFile(), "r")) {
                    input.seek(request.offset());
                    input.readFully(data);
                } catch (IOException e) {
                    throw new AppException("Không đọc được tệp \"" + grant.fileName + "\": "
                            + UdpText.errorMessage(e));
                }
            }
            return FtpProtocol.encodeDownloadChunkResponse(FtpProtocol.STATUS_OK, request.offset(),
                    fileSize, data, "");
        }
    }

    // ------------------------------------------------------------------ cleanup

    private void cleanupIdleSessions() {
        try {
            long now = System.currentTimeMillis();
            for (Map.Entry<UploadKey, UploadSession> entry : uploads.entrySet()) {
                UploadSession session = entry.getValue();
                synchronized (session) {
                    long idle = now - session.lastActivity;
                    if (!session.completed) {
                        if (!session.aborted && idle > FtpProtocol.UPLOAD_IDLE_TIMEOUT_MS) {
                            abortSession(session, "quá hạn "
                                    + (FtpProtocol.UPLOAD_IDLE_TIMEOUT_MS / 1000)
                                    + " giây không hoạt động");
                        }
                    } else if (idle > FtpProtocol.COMPLETED_RETENTION_MS) {
                        uploads.remove(entry.getKey(), session);
                    }
                }
            }
            for (Map.Entry<String, DownloadGrant> entry : grants.entrySet()) {
                DownloadGrant grant = entry.getValue();
                synchronized (grant) {
                    if (now - grant.lastActivity > FtpProtocol.DOWNLOAD_IDLE_TIMEOUT_MS) {
                        grants.remove(entry.getKey(), grant);
                        log("Hết hạn quyền tải xuống \"" + grant.fileName + "\" của "
                                + describeClient(grant.client));
                    }
                }
            }
        } catch (RuntimeException e) {
            log("Lỗi dọn phiên: " + UdpText.errorMessage(e));
        }
    }

    private void cleanupAllUploads() {
        for (UploadSession session : new ArrayList<>(uploads.values())) {
            synchronized (session) {
                if (!session.completed) {
                    abortSession(session, null);
                } else {
                    uploads.remove(session.key, session);
                }
            }
        }
    }

    // ------------------------------------------------------------------ support

    private static byte[] uploadError(int transferId, long nextOffset, String message) {
        try {
            return FtpProtocol.encodeUploadResponse(transferId, FtpProtocol.STATUS_ERROR, nextOffset,
                    safeMessage(message));
        } catch (AppException e) {
            return new byte[0];
        }
    }

    private static byte[] downloadError(long offset, long fileSize, String message) {
        try {
            return FtpProtocol.encodeDownloadChunkResponse(FtpProtocol.STATUS_ERROR, offset, fileSize,
                    new byte[0], safeMessage(message));
        } catch (AppException e) {
            return new byte[0];
        }
    }

    private static String safeMessage(String message) {
        if (message == null || message.isBlank()) {
            return "Lỗi xử lý yêu cầu.";
        }
        return UdpText.preview(message, 500);
    }

    private static void closeQuietly(RandomAccessFile file) {
        if (file != null) {
            try {
                file.close();
            } catch (IOException ignored) {
                // Không còn cách xử lý khác khi dọn tài nguyên.
            }
        }
    }

    private static void deleteQuietly(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
                // Tệp tạm sẽ được dọn ở lần chạy sau nếu hệ điều hành còn khóa tệp.
            }
        }
    }

    private record UploadKey(SocketAddress client, int transferId) {
    }

    private static final class DownloadGrant {
        private final SocketAddress client;
        private final String fileName;
        private final long fileSize;
        private long lastActivity;

        private DownloadGrant(SocketAddress client, String fileName, long fileSize, long lastActivity) {
            this.client = client;
            this.fileName = fileName;
            this.fileSize = fileSize;
            this.lastActivity = lastActivity;
        }
    }

    private static final class UploadSession {
        private final UploadKey key;
        private final String fileName;
        private final Path target;
        private final Path temp;
        private final long fileSize;
        private final RandomAccessFile file;
        private long nextOffset;
        private long lastActivity;
        private boolean completed;
        private boolean aborted;

        private UploadSession(UploadKey key, String fileName, Path target, Path temp,
                long fileSize, RandomAccessFile file) {
            this.key = key;
            this.fileName = fileName;
            this.target = target;
            this.temp = temp;
            this.fileSize = fileSize;
            this.file = file;
            this.nextOffset = 0L;
            this.lastActivity = System.currentTimeMillis();
        }
    }
}
