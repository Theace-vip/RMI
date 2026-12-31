package udp.socket.bai3;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import udp.socket.common.AppException;
import udp.socket.common.UdpText;

/**
 * Đặc tả gói tin cho FTP mô phỏng trên UDP (Bài 3) khi mọi thao tác phải qua server duyệt.
 *
 * Nhóm yêu cầu cần duyệt (nằm trong payload của khung ApprovalProtocol):
 * - 1  LIST_REQ              yêu cầu danh sách tệp
 * - 3  UPLOAD_START          mở phiên tải lên (mã phiên, tên tệp, kích thước)
 * - 7  DOWNLOAD_OPEN         mở quyền tải xuống (tên tệp)
 *
 * Nhóm gói tin trực tiếp (đã được cấp quyền bằng phiên/mã token ở bước duyệt):
 * - 2  LIST_RESP             phản hồi danh sách (payload của OK khi duyệt LIST_REQ)
 * - 4  UPLOAD_RESP           phản hồi mở phiên / ACK từng khối tải lên
 * - 5  UPLOAD_CHUNK          một khối dữ liệu tải lên
 * - 6  UPLOAD_ABORT          hủy phiên tải lên
 * - 8  DOWNLOAD_OPEN_RESP    phản hồi mở tải xuống (payload của OK khi duyệt DOWNLOAD_OPEN)
 * - 9  DOWNLOAD_CHUNK_REQ    yêu cầu một khối tải xuống (kèm mã token)
 * - 10 DOWNLOAD_CHUNK_RESP   phản hồi một khối tải xuống
 *
 * Tất cả số nguyên nhiều byte dùng DataOutputStream/DataInputStream (big-endian).
 * Chuỗi dùng [int độ dài byte][byte UTF-8].
 */
public final class FtpProtocol {

    public static final int TYPE_LIST_REQ = 1;
    public static final int TYPE_LIST_RESP = 2;
    public static final int TYPE_UPLOAD_START = 3;
    public static final int TYPE_UPLOAD_RESP = 4;
    public static final int TYPE_UPLOAD_CHUNK = 5;
    public static final int TYPE_UPLOAD_ABORT = 6;
    public static final int TYPE_DOWNLOAD_OPEN = 7;
    public static final int TYPE_DOWNLOAD_OPEN_RESP = 8;
    public static final int TYPE_DOWNLOAD_CHUNK_REQ = 9;
    public static final int TYPE_DOWNLOAD_CHUNK_RESP = 10;

    public static final int STATUS_OK = 0;
    public static final int STATUS_ERROR = 1;

    public static final int MAX_CHUNK_SIZE = 8192;
    public static final long MAX_FILE_SIZE = 100L * 1024 * 1024;
    public static final int MAX_FILENAME_CHARS = 200;
    public static final int MAX_FILENAME_BYTES = 512;
    public static final int MAX_MESSAGE_BYTES = 1024;
    public static final int MAX_LIST_TEXT_BYTES = 16_000;
    public static final int MAX_LIST_FILES = 200;
    public static final int MAX_TOKEN_BYTES = 80;
    public static final int MAX_DATAGRAM_BYTES = 32 * 1024;

    public static final int CLIENT_TIMEOUT_MS = 2000;
    public static final int CLIENT_MAX_ATTEMPTS = 4;
    public static final long UPLOAD_IDLE_TIMEOUT_MS = 60_000;
    public static final long DOWNLOAD_IDLE_TIMEOUT_MS = 60_000;
    public static final long COMPLETED_RETENTION_MS = 120_000;

    private FtpProtocol() {
    }

    // ------------------------------------------------------------------ records

    public record ListRequest() {
    }

    public record ListResponse(int status, String text) {
    }

    public record UploadStart(int transferId, String fileName, long fileSize) {
    }

    public record UploadResponse(int transferId, int status, long nextOffset, String message) {
    }

    public record UploadChunk(int transferId, long offset, byte[] data) {

        public UploadChunk {
            data = data == null ? new byte[0] : data.clone();
        }

        @Override
        public byte[] data() {
            return data.clone();
        }
    }

    public record UploadAbort(int transferId) {
    }

    public record DownloadOpen(String fileName) {
    }

    public record DownloadOpenResponse(int status, String token, long fileSize, String message) {
    }

    public record DownloadChunkRequest(String token, long offset, int maxLength) {
    }

    public record DownloadChunkResponse(int status, long offset, long fileSize, byte[] data, String message) {

        public DownloadChunkResponse {
            data = data == null ? new byte[0] : data.clone();
        }

        @Override
        public byte[] data() {
            return data.clone();
        }
    }

    // ------------------------------------------------------------------ helpers

    public static int typeOf(byte[] data) {
        if (data == null || data.length == 0) {
            return -1;
        }
        return data[0] & 0xFF;
    }

    public static int newTransferId() {
        return ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
    }

    public static void validateStatus(int status) throws AppException {
        if (status != STATUS_OK && status != STATUS_ERROR) {
            throw new AppException("Mã trạng thái không hợp lệ: " + status + ".");
        }
    }

    public static String formatSize(long bytes) {
        if (bytes < 0) {
            return "?";
        }
        if (bytes < 1024) {
            return bytes + " B";
        }
        double value = bytes / 1024.0;
        String[] units = {"KB", "MB", "GB"};
        int unit = 0;
        while (value >= 1024.0 && unit < units.length - 1) {
            value /= 1024.0;
            unit++;
        }
        String pattern = value >= 100.0 ? "%.0f %s" : "%.1f %s";
        return String.format(Locale.ROOT, pattern, value, units[unit]);
    }

    /**
     * Kiểm tra tên tệp trước khi dùng làm đường dẫn. Trả về null nếu hợp lệ,
     * ngược lại trả về thông điệp lỗi tiếng Việt.
     */
    public static String checkFileName(String name) {
        if (name == null || name.isEmpty()) {
            return "Tên tệp không được để trống.";
        }
        if (!name.equals(name.strip())) {
            return "Tên tệp không được bắt đầu hoặc kết thúc bằng khoảng trắng.";
        }
        if (name.length() > MAX_FILENAME_CHARS) {
            return "Tên tệp quá dài: tối đa " + MAX_FILENAME_CHARS + " ký tự.";
        }
        if (name.getBytes(StandardCharsets.UTF_8).length > MAX_FILENAME_BYTES) {
            return "Tên tệp quá dài: tối đa " + MAX_FILENAME_BYTES + " byte UTF-8.";
        }
        if (name.startsWith(".")) {
            return "Tên tệp không được bắt đầu bằng dấu chấm.";
        }
        if (name.endsWith(".")) {
            return "Tên tệp không được kết thúc bằng dấu chấm.";
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return "Tên tệp không được chứa ký tự điều khiển.";
            }
            if ("<>:\"/\\|?*".indexOf(c) >= 0) {
                return "Tên tệp không được chứa các ký tự < > : \" / \\ | ? *.";
            }
        }
        int dot = name.indexOf('.');
        String base = (dot >= 0 ? name.substring(0, dot) : name).stripTrailing();
        if (base.matches("(?i)CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) {
            return "Tên tệp trùng tên thiết bị đặc biệt của Windows.";
        }
        return null;
    }

    public static void requireValidFileName(String name) throws AppException {
        String error = checkFileName(name);
        if (error != null) {
            throw new AppException(error);
        }
    }

    private static void requireValidToken(String token) throws AppException {
        if (token == null || token.isBlank()) {
            throw new AppException("Mã token tải xuống không được để trống.");
        }
        if (token.getBytes(StandardCharsets.UTF_8).length > MAX_TOKEN_BYTES) {
            throw new AppException("Mã token tải xuống quá dài.");
        }
    }

    // ------------------------------------------------------------------ codec helpers

    @FunctionalInterface
    private interface BodyWriter {
        void write(DataOutputStream out) throws IOException, AppException;
    }

    private static byte[] encode(int type, BodyWriter writer) throws AppException {
        try (ByteArrayOutputStream buffer = new ByteArrayOutputStream(64);
                DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeByte(type);
            writer.write(out);
            out.flush();
            return buffer.toByteArray();
        } catch (IOException e) {
            throw new AppException("Không mã hóa được gói tin.", e);
        }
    }

    private static DataInputStream begin(byte[] data, int expectedType) throws AppException {
        if (data == null || data.length == 0) {
            throw new AppException("Gói tin rỗng hoặc không hợp lệ.");
        }
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        try {
            int type = in.readUnsignedByte();
            if (type != expectedType) {
                throw new AppException("Loại gói tin không đúng: nhận " + type
                        + ", mong đợi " + expectedType + ".");
            }
            return in;
        } catch (IOException e) {
            throw malformed();
        }
    }

    private static AppException malformed() {
        return new AppException("Gói tin bị cắt ngắn hoặc sai định dạng.");
    }

    private static void writeText(DataOutputStream out, String value, int maxBytes) throws IOException, AppException {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maxBytes) {
            throw new AppException("Nội dung chuỗi vượt quá giới hạn " + maxBytes + " byte.");
        }
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readText(DataInputStream in, int maxBytes) throws IOException, AppException {
        int length = in.readInt();
        if (length < 0 || length > maxBytes) {
            throw new AppException("Độ dài chuỗi trong gói tin không hợp lệ.");
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return UdpText.decode(bytes, maxBytes, "Chuỗi trong gói tin quá dài.");
    }

    private static int readStatus(DataInputStream in) throws IOException, AppException {
        int status = in.readUnsignedByte();
        validateStatus(status);
        return status;
    }

    // ------------------------------------------------------------------ 1, 2: LIST

    public static byte[] encodeListRequest() throws AppException {
        return encode(TYPE_LIST_REQ, out -> {
        });
    }

    public static ListRequest decodeListRequest(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_LIST_REQ);
        try {
            if (in.read() != -1) {
                throw new AppException("Gói tin yêu cầu danh sách có dữ liệu thừa.");
            }
            return new ListRequest();
        } catch (IOException e) {
            throw malformed();
        }
    }

    public static byte[] encodeListResponse(int status, String text) throws AppException {
        validateStatus(status);
        return encode(TYPE_LIST_RESP, out -> {
            out.writeByte(status);
            writeText(out, text, MAX_LIST_TEXT_BYTES);
        });
    }

    public static ListResponse decodeListResponse(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_LIST_RESP);
        try {
            int status = readStatus(in);
            String text = readText(in, MAX_LIST_TEXT_BYTES);
            if (in.read() != -1) {
                throw new AppException("Gói tin phản hồi danh sách có dữ liệu thừa.");
            }
            return new ListResponse(status, text);
        } catch (IOException e) {
            throw malformed();
        }
    }

    // ------------------------------------------------------------------ 3, 4: UPLOAD START / RESP

    public static byte[] encodeUploadStart(int transferId, String fileName, long fileSize) throws AppException {
        if (transferId <= 0) {
            throw new AppException("Mã phiên tải lên phải là số dương.");
        }
        requireValidFileName(fileName);
        return encode(TYPE_UPLOAD_START, out -> {
            out.writeInt(transferId);
            writeText(out, fileName, MAX_FILENAME_BYTES);
            out.writeLong(fileSize);
        });
    }

    public static UploadStart decodeUploadStart(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_UPLOAD_START);
        try {
            int transferId = in.readInt();
            String fileName = readText(in, MAX_FILENAME_BYTES);
            long fileSize = in.readLong();
            if (in.read() != -1) {
                throw new AppException("Gói tin mở phiên tải lên có dữ liệu thừa.");
            }
            return new UploadStart(transferId, fileName, fileSize);
        } catch (IOException e) {
            throw malformed();
        }
    }

    public static byte[] encodeUploadResponse(int transferId, int status, long nextOffset, String message)
            throws AppException {
        validateStatus(status);
        return encode(TYPE_UPLOAD_RESP, out -> {
            out.writeInt(transferId);
            out.writeByte(status);
            out.writeLong(nextOffset);
            writeText(out, message, MAX_MESSAGE_BYTES);
        });
    }

    public static UploadResponse decodeUploadResponse(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_UPLOAD_RESP);
        try {
            int transferId = in.readInt();
            int status = readStatus(in);
            long nextOffset = in.readLong();
            String message = readText(in, MAX_MESSAGE_BYTES);
            if (in.read() != -1) {
                throw new AppException("Gói tin phản hồi tải lên có dữ liệu thừa.");
            }
            return new UploadResponse(transferId, status, nextOffset, message);
        } catch (IOException e) {
            throw malformed();
        }
    }

    // ------------------------------------------------------------------ 5, 6: UPLOAD CHUNK / ABORT

    public static byte[] encodeUploadChunk(int transferId, long offset, byte[] chunk) throws AppException {
        if (transferId <= 0) {
            throw new AppException("Mã phiên tải lên phải là số dương.");
        }
        if (offset < 0) {
            throw new AppException("Vị trí khối dữ liệu không được âm.");
        }
        if (chunk == null || chunk.length == 0) {
            throw new AppException("Khối dữ liệu rỗng.");
        }
        if (chunk.length > MAX_CHUNK_SIZE) {
            throw new AppException("Khối dữ liệu vượt quá " + MAX_CHUNK_SIZE + " byte.");
        }
        return encode(TYPE_UPLOAD_CHUNK, out -> {
            out.writeInt(transferId);
            out.writeLong(offset);
            out.writeInt(chunk.length);
            out.write(chunk);
        });
    }

    public static UploadChunk decodeUploadChunk(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_UPLOAD_CHUNK);
        try {
            int transferId = in.readInt();
            long offset = in.readLong();
            int length = in.readInt();
            if (length <= 0 || length > MAX_CHUNK_SIZE) {
                throw new AppException("Độ dài khối dữ liệu không hợp lệ: " + length + ".");
            }
            byte[] chunk = new byte[length];
            in.readFully(chunk);
            if (in.read() != -1) {
                throw new AppException("Gói tin khối dữ liệu có dữ liệu thừa.");
            }
            return new UploadChunk(transferId, offset, chunk);
        } catch (IOException e) {
            throw malformed();
        }
    }

    public static byte[] encodeUploadAbort(int transferId) throws AppException {
        if (transferId <= 0) {
            throw new AppException("Mã phiên tải lên phải là số dương.");
        }
        return encode(TYPE_UPLOAD_ABORT, out -> out.writeInt(transferId));
    }

    public static UploadAbort decodeUploadAbort(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_UPLOAD_ABORT);
        try {
            int transferId = in.readInt();
            if (in.read() != -1) {
                throw new AppException("Gói tin hủy tải lên có dữ liệu thừa.");
            }
            return new UploadAbort(transferId);
        } catch (IOException e) {
            throw malformed();
        }
    }

    // ------------------------------------------------------------------ 7, 8: DOWNLOAD OPEN

    public static byte[] encodeDownloadOpen(String fileName) throws AppException {
        requireValidFileName(fileName);
        return encode(TYPE_DOWNLOAD_OPEN, out -> writeText(out, fileName, MAX_FILENAME_BYTES));
    }

    public static DownloadOpen decodeDownloadOpen(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_DOWNLOAD_OPEN);
        try {
            String fileName = readText(in, MAX_FILENAME_BYTES);
            if (in.read() != -1) {
                throw new AppException("Gói tin mở tải xuống có dữ liệu thừa.");
            }
            return new DownloadOpen(fileName);
        } catch (IOException e) {
            throw malformed();
        }
    }

    public static byte[] encodeDownloadOpenResponse(int status, String token, long fileSize, String message)
            throws AppException {
        validateStatus(status);
        return encode(TYPE_DOWNLOAD_OPEN_RESP, out -> {
            out.writeByte(status);
            writeText(out, token == null ? "" : token, MAX_TOKEN_BYTES);
            out.writeLong(fileSize);
            writeText(out, message, MAX_MESSAGE_BYTES);
        });
    }

    public static DownloadOpenResponse decodeDownloadOpenResponse(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_DOWNLOAD_OPEN_RESP);
        try {
            int status = readStatus(in);
            String token = readText(in, MAX_TOKEN_BYTES);
            long fileSize = in.readLong();
            String message = readText(in, MAX_MESSAGE_BYTES);
            if (in.read() != -1) {
                throw new AppException("Gói tin phản hồi mở tải xuống có dữ liệu thừa.");
            }
            return new DownloadOpenResponse(status, token, fileSize, message);
        } catch (IOException e) {
            throw malformed();
        }
    }

    // ------------------------------------------------------------------ 9, 10: DOWNLOAD CHUNK

    public static byte[] encodeDownloadChunkRequest(String token, long offset, int maxLength) throws AppException {
        requireValidToken(token);
        if (offset < 0) {
            throw new AppException("Vị trí đọc không được âm.");
        }
        if (maxLength < 1 || maxLength > MAX_CHUNK_SIZE) {
            throw new AppException("Độ dài yêu cầu phải nằm trong khoảng 1 đến " + MAX_CHUNK_SIZE + ".");
        }
        return encode(TYPE_DOWNLOAD_CHUNK_REQ, out -> {
            writeText(out, token, MAX_TOKEN_BYTES);
            out.writeLong(offset);
            out.writeInt(maxLength);
        });
    }

    public static DownloadChunkRequest decodeDownloadChunkRequest(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_DOWNLOAD_CHUNK_REQ);
        try {
            String token = readText(in, MAX_TOKEN_BYTES);
            long offset = in.readLong();
            int maxLength = in.readInt();
            if (in.read() != -1) {
                throw new AppException("Gói tin yêu cầu khối tải xuống có dữ liệu thừa.");
            }
            return new DownloadChunkRequest(token, offset, maxLength);
        } catch (IOException e) {
            throw malformed();
        }
    }

    public static byte[] encodeDownloadChunkResponse(int status, long offset, long fileSize, byte[] chunk,
            String message) throws AppException {
        validateStatus(status);
        byte[] data = chunk == null ? new byte[0] : chunk;
        if (data.length > MAX_CHUNK_SIZE) {
            throw new AppException("Khối dữ liệu vượt quá " + MAX_CHUNK_SIZE + " byte.");
        }
        return encode(TYPE_DOWNLOAD_CHUNK_RESP, out -> {
            out.writeByte(status);
            out.writeLong(offset);
            out.writeLong(fileSize);
            out.writeInt(data.length);
            out.write(data);
            writeText(out, message, MAX_MESSAGE_BYTES);
        });
    }

    public static DownloadChunkResponse decodeDownloadChunkResponse(byte[] data) throws AppException {
        DataInputStream in = begin(data, TYPE_DOWNLOAD_CHUNK_RESP);
        try {
            int status = readStatus(in);
            long offset = in.readLong();
            long fileSize = in.readLong();
            int length = in.readInt();
            if (length < 0 || length > MAX_CHUNK_SIZE) {
                throw new AppException("Độ dài khối dữ liệu không hợp lệ: " + length + ".");
            }
            byte[] chunk = new byte[length];
            in.readFully(chunk);
            String message = readText(in, MAX_MESSAGE_BYTES);
            if (in.read() != -1) {
                throw new AppException("Gói tin phản hồi khối tải xuống có dữ liệu thừa.");
            }
            return new DownloadChunkResponse(status, offset, fileSize, chunk, message);
        } catch (IOException e) {
            throw malformed();
        }
    }
}
