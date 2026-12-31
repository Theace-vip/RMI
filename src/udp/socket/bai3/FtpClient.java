package udp.socket.bai3;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import udp.socket.common.AppException;
import udp.socket.common.ApprovalClient;
import udp.socket.common.TailscaleNet;
import udp.socket.common.UdpRequester;
import udp.socket.common.UdpText;

/**
 * Client FTP mô phỏng trên UDP (Bài 3) khi mọi thao tác phải qua server duyệt.
 *
 * - Lấy danh sách, mở phiên tải lên, mở quyền tải xuống: gửi yêu cầu chờ duyệt và
 *   chờ người vận hành server bấm Duyệt hoặc Từ chối.
 * - Sau khi được duyệt: các khối tải lên đi theo mã phiên, các khối tải xuống đi
 *   theo mã token mà server cấp; client tự gửi lại khi hết thời gian chờ.
 * - Mọi gói tin dùng chung một socket để server nhận diện đúng địa chỉ client.
 */
public final class FtpClient implements AutoCloseable {

    public interface Listener {
        default void onLog(String message) {
        }

        default void onProgress(long done, long total) {
        }

        /**
         * Server đã nhận yêu cầu và đang chờ người vận hành duyệt.
         */
        default void onPending(String action) {
        }
    }

    private static final Listener SILENT = new Listener() {
    };

    private final InetAddress serverAddress;
    private final int serverPort;
    private final int timeoutMs;
    private final int maxAttempts;
    private final DatagramSocket socket;
    private final byte[] receiveBuffer = new byte[FtpProtocol.MAX_DATAGRAM_BYTES];

    public FtpClient(String host, int port) throws AppException {
        this(host, port, FtpProtocol.CLIENT_TIMEOUT_MS, FtpProtocol.CLIENT_MAX_ATTEMPTS);
    }

    public FtpClient(String host, int port, int timeoutMs, int maxAttempts) throws AppException {
        this.serverAddress = TailscaleNet.resolveServer(host);
        UdpRequester.validatePort(port);
        if (timeoutMs <= 0 || maxAttempts <= 0) {
            throw new IllegalArgumentException("timeoutMs và maxAttempts phải lớn hơn 0.");
        }
        this.serverPort = port;
        this.timeoutMs = timeoutMs;
        this.maxAttempts = maxAttempts;
        try {
            this.socket = new DatagramSocket();
        } catch (SocketException e) {
            throw new AppException("Không mở được socket UDP: " + UdpText.errorMessage(e));
        }
    }

    @Override
    public void close() {
        socket.close();
    }

    // ------------------------------------------------------------------ public API

    /**
     * Lấy danh sách tệp trên server (cần server duyệt).
     */
    public List<RemoteFile> listFiles(Listener listener) throws AppException {
        Listener output = listener == null ? SILENT : listener;
        byte[] request = FtpProtocol.encodeListRequest();
        byte[] data = ApprovalClient.request(socket, serverAddress, serverPort, FtpServer.ACTION_LIST,
                request, action -> output.onPending(action));
        FtpProtocol.ListResponse response = FtpProtocol.decodeListResponse(data);
        if (response.status() == FtpProtocol.STATUS_ERROR) {
            throw new AppException(serverMessage(response.text()));
        }

        List<RemoteFile> files = new ArrayList<>();
        String text = response.text();
        if (text.isEmpty()) {
            return files;
        }
        for (String line : text.split("\n")) {
            if (line.isEmpty()) {
                continue;
            }
            int tab = line.indexOf('\t');
            if (tab <= 0 || tab >= line.length() - 1) {
                throw new AppException("Danh sách tệp từ server sai định dạng.");
            }
            String name = line.substring(0, tab);
            String nameError = FtpProtocol.checkFileName(name);
            if (nameError != null) {
                throw new AppException("Danh sách tệp từ server chứa tên không hợp lệ: " + nameError);
            }
            long size;
            try {
                size = Long.parseLong(line.substring(tab + 1));
            } catch (NumberFormatException e) {
                throw new AppException("Kích thước tệp trong danh sách không hợp lệ.");
            }
            if (size < 0 || size > FtpProtocol.MAX_FILE_SIZE) {
                throw new AppException("Kích thước tệp trong danh sách vượt quá giới hạn.");
            }
            files.add(new RemoteFile(name, size));
        }
        return files;
    }

    /**
     * Tải một tệp lên server: mở phiên (chờ duyệt), sau đó gửi từng khối 8 KB
     * theo mã phiên đã được cấp và chờ ACK, gửi lại khi cần.
     */
    public void upload(Path localFile, Listener listener) throws AppException {
        Objects.requireNonNull(localFile, "localFile");
        Listener output = listener == null ? SILENT : listener;

        if (!Files.isRegularFile(localFile)) {
            throw new AppException("Tệp nguồn không tồn tại hoặc không phải tệp thường: " + localFile);
        }
        String fileName = localFile.getFileName().toString();
        FtpProtocol.requireValidFileName(fileName);

        long fileSize;
        try {
            fileSize = Files.size(localFile);
        } catch (IOException e) {
            throw new AppException("Không đọc được kích thước tệp nguồn: " + UdpText.errorMessage(e));
        }
        if (fileSize > FtpProtocol.MAX_FILE_SIZE) {
            throw new AppException("Tệp vượt quá giới hạn tải lên "
                    + FtpProtocol.formatSize(FtpProtocol.MAX_FILE_SIZE) + ".");
        }

        int transferId = FtpProtocol.newTransferId();
        boolean succeeded = false;
        try {
            byte[] startRequest = FtpProtocol.encodeUploadStart(transferId, fileName, fileSize);
            byte[] startData = ApprovalClient.request(socket, serverAddress, serverPort,
                    FtpServer.ACTION_UPLOAD_PREFIX + "\"" + fileName + "\"", startRequest,
                    action -> output.onPending(action));
            FtpProtocol.UploadResponse startResponse = FtpProtocol.decodeUploadResponse(startData);
            if (startResponse.status() == FtpProtocol.STATUS_ERROR) {
                throw new AppException("Server từ chối tải lên: " + serverMessage(startResponse.message()));
            }
            if (startResponse.transferId() != transferId) {
                throw new AppException("Phản hồi tải lên không khớp mã phiên.");
            }

            long offset = startResponse.nextOffset();
            if (offset < 0 || offset > fileSize) {
                throw new AppException("Vị trí tiếp nhận từ server không hợp lệ.");
            }
            output.onLog("Bắt đầu tải lên \"" + fileName + "\" (" + FtpProtocol.formatSize(fileSize) + ").");
            output.onProgress(offset, fileSize);

            if (offset < fileSize) {
                byte[] buffer = new byte[FtpProtocol.MAX_CHUNK_SIZE];
                try (InputStream input = Files.newInputStream(localFile)) {
                    input.skipNBytes(offset);
                    while (offset < fileSize) {
                        if (Thread.currentThread().isInterrupted()) {
                            throw new AppException("Đã hủy tải lên.");
                        }
                        int toRead = (int) Math.min(buffer.length, fileSize - offset);
                        int read = input.readNBytes(buffer, 0, toRead);
                        if (read != toRead) {
                            throw new AppException("Tệp nguồn đã thay đổi trong khi đang tải lên.");
                        }
                        byte[] chunk = Arrays.copyOf(buffer, read);
                        long chunkOffset = offset;
                        long expectedOffset = offset + read;
                        byte[] chunkRequest = FtpProtocol.encodeUploadChunk(transferId, chunkOffset, chunk);
                        byte[] chunkData = exchange(chunkRequest, FtpProtocol.TYPE_UPLOAD_RESP,
                                packet -> acceptUploadResponse(packet, transferId, fileSize, expectedOffset),
                                "gửi khối dữ liệu tại vị trí " + chunkOffset);
                        FtpProtocol.UploadResponse ack = FtpProtocol.decodeUploadResponse(chunkData);
                        if (ack.status() == FtpProtocol.STATUS_ERROR) {
                            throw new AppException("Server từ chối khối dữ liệu: " + serverMessage(ack.message()));
                        }
                        if (ack.nextOffset() != expectedOffset) {
                            throw new AppException("Server xác nhận sai vị trí (nhận " + ack.nextOffset()
                                    + ", mong đợi " + expectedOffset + ").");
                        }
                        offset = expectedOffset;
                        output.onProgress(offset, fileSize);
                    }
                } catch (IOException e) {
                    throw new AppException("Lỗi đọc tệp nguồn: " + UdpText.errorMessage(e));
                }
            }

            succeeded = true;
            output.onProgress(fileSize, fileSize);
            output.onLog("Tải lên hoàn tất: \"" + fileName + "\" (" + FtpProtocol.formatSize(fileSize) + ").");
        } finally {
            if (!succeeded) {
                sendAbortBestEffort(transferId);
            }
        }
    }

    /**
     * Tải một tệp từ server về thư mục chỉ định: mở quyền tải xuống (chờ duyệt),
     * sau đó nhận từng khối theo mã token. Tệp được ghi vào tệp tạm và chỉ đổi tên
     * khi nhận đủ dữ liệu. Nếu tên đã tồn tại, tên mới có dạng "ten (1).ext".
     */
    public Path download(String remoteName, Path downloadDirectory, Listener listener) throws AppException {
        Objects.requireNonNull(downloadDirectory, "downloadDirectory");
        Listener output = listener == null ? SILENT : listener;
        FtpProtocol.requireValidFileName(remoteName);

        Path directory;
        try {
            directory = downloadDirectory.toAbsolutePath().normalize();
            Files.createDirectories(directory);
            if (!Files.isDirectory(directory)) {
                throw new IOException("Đường dẫn không phải thư mục.");
            }
        } catch (IOException e) {
            throw new AppException("Không tạo được thư mục tải xuống: " + UdpText.errorMessage(e));
        }

        try {
            byte[] openRequest = FtpProtocol.encodeDownloadOpen(remoteName);
            byte[] openData = ApprovalClient.request(socket, serverAddress, serverPort,
                    FtpServer.ACTION_DOWNLOAD_PREFIX + "\"" + remoteName + "\"", openRequest,
                    action -> output.onPending(action));
            FtpProtocol.DownloadOpenResponse open = FtpProtocol.decodeDownloadOpenResponse(openData);
            if (open.status() == FtpProtocol.STATUS_ERROR) {
                throw new AppException("Server từ chối tải xuống: " + serverMessage(open.message()));
            }
            String token = open.token();
            if (token == null || token.isBlank()) {
                throw new AppException("Server không cấp mã token tải xuống.");
            }
            long fileSize = open.fileSize();
            if (fileSize < 0 || fileSize > FtpProtocol.MAX_FILE_SIZE) {
                throw new AppException("Kích thước tệp từ server không hợp lệ.");
            }

            long offset = 0L;
            RandomAccessFile targetFile = null;
            Path finalPath = null;
            Path tempFile = null;
            boolean completed = false;
            try {
                finalPath = uniqueDownloadPath(directory, remoteName);
                tempFile = finalPath.resolveSibling(".part-" + UUID.randomUUID() + "-"
                        + finalPath.getFileName());
                targetFile = new RandomAccessFile(tempFile.toFile(), "rw");
                targetFile.setLength(0);
                output.onLog("Bắt đầu tải xuống \"" + remoteName + "\" ("
                        + FtpProtocol.formatSize(fileSize) + ") → " + finalPath);
                output.onProgress(0L, fileSize);

                while (offset < fileSize) {
                    if (Thread.currentThread().isInterrupted()) {
                        throw new AppException("Đã hủy tải xuống.");
                    }
                    long requestedOffset = offset;
                    byte[] request = FtpProtocol.encodeDownloadChunkRequest(token, requestedOffset,
                            FtpProtocol.MAX_CHUNK_SIZE);
                    byte[] packet = exchange(request, FtpProtocol.TYPE_DOWNLOAD_CHUNK_RESP,
                            data -> acceptDownloadChunkResponse(data, requestedOffset),
                            "tải khối dữ liệu tại vị trí " + requestedOffset);
                    FtpProtocol.DownloadChunkResponse response = FtpProtocol.decodeDownloadChunkResponse(packet);
                    if (response.status() == FtpProtocol.STATUS_ERROR) {
                        throw new AppException("Server từ chối khối dữ liệu: "
                                + serverMessage(response.message()));
                    }
                    if (response.offset() != offset) {
                        throw new AppException("Phản hồi tải xuống có vị trí không khớp.");
                    }
                    if (response.fileSize() != fileSize) {
                        throw new AppException("Tệp trên server đã thay đổi trong khi đang tải xuống.");
                    }

                    byte[] chunk = response.data();
                    if (chunk.length == 0) {
                        throw new AppException("Server trả về khối dữ liệu rỗng trước khi hết tệp.");
                    }
                    if ((long) chunk.length > fileSize - offset) {
                        throw new AppException("Khối dữ liệu từ server vượt quá kích thước tệp.");
                    }

                    targetFile.seek(offset);
                    targetFile.write(chunk);
                    offset += chunk.length;
                    output.onProgress(offset, fileSize);
                }

                targetFile.close();
                targetFile = null;
                Files.move(tempFile, finalPath);
                tempFile = null;
                completed = true;
                output.onProgress(fileSize, fileSize);
                output.onLog("Tải xuống hoàn tất. Đã lưu: " + finalPath);
                return finalPath;
            } catch (IOException e) {
                throw new AppException("Lỗi ghi tệp tải xuống: " + UdpText.errorMessage(e));
            } finally {
                if (targetFile != null) {
                    try {
                        targetFile.close();
                    } catch (IOException ignored) {
                        // Đang dọn tài nguyên sau lỗi.
                    }
                }
                if (!completed && tempFile != null) {
                    try {
                        Files.deleteIfExists(tempFile);
                    } catch (IOException ignored) {
                        // Tệp tạm sẽ được dọn ở lần chạy sau nếu hệ điều hành còn khóa tệp.
                    }
                }
            }
        } catch (RuntimeException e) {
            throw new AppException("Lỗi tải xuống: " + UdpText.errorMessage(e));
        }
    }

    // ------------------------------------------------------------------ exchange engine

    /**
     * Gửi yêu cầu trực tiếp (đã có phiên/token được duyệt), chờ phản hồi đúng loại
     * và đúng điều kiện tương quan. Nếu hết thời gian chờ thì gửi lại, tối đa
     * {@code maxAttempts} lần.
     */
    private byte[] exchange(byte[] request, int expectedType, Predicate<byte[]> accept,
            String action) throws AppException {
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new AppException("Thao tác đã bị hủy.");
            }
            try {
                socket.send(new DatagramPacket(request, request.length, serverAddress, serverPort));
            } catch (IOException e) {
                throw new AppException("Không gửi được yêu cầu: " + UdpText.errorMessage(e));
            }

            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            while (true) {
                long remainingNanos = deadline - System.nanoTime();
                if (remainingNanos <= 0) {
                    break;
                }
                int remainingMs = (int) Math.min(Integer.MAX_VALUE,
                        Math.max(1L, TimeUnit.NANOSECONDS.toMillis(remainingNanos)));
                try {
                    socket.setSoTimeout(remainingMs);
                } catch (SocketException e) {
                    throw new AppException("Không cấu hình được thời gian chờ: "
                            + UdpText.errorMessage(e));
                }

                DatagramPacket packet = new DatagramPacket(receiveBuffer, receiveBuffer.length);
                try {
                    socket.receive(packet);
                } catch (SocketTimeoutException e) {
                    break;
                } catch (IOException e) {
                    if (socket.isClosed()) {
                        throw new AppException("Socket UDP đã đóng.");
                    }
                    throw new AppException("Lỗi nhận phản hồi: " + UdpText.errorMessage(e));
                }

                if (!packet.getAddress().equals(serverAddress) || packet.getPort() != serverPort) {
                    continue;
                }
                byte[] data = Arrays.copyOfRange(packet.getData(), packet.getOffset(),
                        packet.getOffset() + packet.getLength());
                if (FtpProtocol.typeOf(data) != expectedType) {
                    continue;
                }
                boolean accepted;
                try {
                    accepted = accept.test(data);
                } catch (RuntimeException e) {
                    accepted = false;
                }
                if (accepted) {
                    return data;
                }
            }
        }
        throw new AppException("Hết thời gian chờ khi " + action + " (đã thử " + maxAttempts
                + " lần). Hãy kiểm tra server đã chạy và đúng cổng chưa.");
    }

    private static boolean acceptUploadResponse(byte[] packet, int transferId, long fileSize,
            long expectedOffset) {
        try {
            FtpProtocol.UploadResponse response = FtpProtocol.decodeUploadResponse(packet);
            if (response.transferId() != transferId) {
                return false;
            }
            if (response.status() == FtpProtocol.STATUS_ERROR) {
                return true;
            }
            if (expectedOffset < 0) {
                return response.nextOffset() >= 0 && response.nextOffset() <= fileSize;
            }
            return response.nextOffset() == expectedOffset;
        } catch (AppException e) {
            return false;
        }
    }

    private static boolean acceptDownloadChunkResponse(byte[] packet, long requestedOffset) {
        try {
            FtpProtocol.DownloadChunkResponse response = FtpProtocol.decodeDownloadChunkResponse(packet);
            return response.status() == FtpProtocol.STATUS_ERROR || response.offset() == requestedOffset;
        } catch (AppException e) {
            return false;
        }
    }

    private void sendAbortBestEffort(int transferId) {
        try {
            byte[] request = FtpProtocol.encodeUploadAbort(transferId);
            socket.send(new DatagramPacket(request, request.length, serverAddress, serverPort));
        } catch (AppException | IOException ignored) {
            // Hủy là thao tác cố gắng tối đa; server cũng tự dọn phiên quá hạn.
        }
    }

    private static String serverMessage(String message) {
        return message == null || message.isBlank() ? "Server báo lỗi." : message;
    }

    private static Path uniqueDownloadPath(Path directory, String fileName) {
        Path candidate = directory.resolve(fileName);
        if (!Files.exists(candidate)) {
            return candidate;
        }
        String base = fileName;
        String extension = "";
        int dot = fileName.lastIndexOf('.');
        if (dot > 0) {
            base = fileName.substring(0, dot);
            extension = fileName.substring(dot);
        }
        for (int index = 1; index < 100_000; index++) {
            candidate = directory.resolve(base + " (" + index + ")" + extension);
            if (!Files.exists(candidate)) {
                return candidate;
            }
        }
        return directory.resolve(base + " (" + UUID.randomUUID().toString().substring(0, 8) + ")"
                + extension);
    }
}
