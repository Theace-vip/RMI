package udp.socket.common;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import udp.socket.common.UdpWorkerServer;

/**
 * Khung gói tin chung cho yêu cầu cần server duyệt.
 *
 * Yêu cầu:  [0x41 ('A')][tên client][mã yêu cầu][payload]
 * Phản hồi: [0x52 ('R')][trạng thái][mã yêu cầu][payload]
 *   trạng thái 0 = OK (payload là kết quả), 1 = ERROR (payload là thông điệp lỗi),
 *   2 = PENDING (đã nhận, đang chờ người vận hành server duyệt).
 *
 * Chuỗi dùng dạng [int độ dài byte][byte UTF-8]. Byte đầu khác với các loại gói tin
 * FTP trực tiếp (1..10) nên một cổng UDP có thể nhận cả yêu cầu duyệt và gói dữ liệu.
 */
public final class ApprovalProtocol {

    public static final int REQUEST_MAGIC = 0x41;
    public static final int RESPONSE_MAGIC = 0x52;

    public static final int STATUS_OK = 0;
    public static final int STATUS_ERROR = 1;
    public static final int STATUS_PENDING = 2;

    public static final int MAX_CLIENT_NAME_BYTES = 160;
    public static final int MAX_REQUEST_ID_BYTES = 80;
    public static final int MAX_ERROR_BYTES = 2048;
    public static final int MAX_PAYLOAD_BYTES = 60_000;
    public static final int MAX_DATAGRAM_BYTES = 64 * 1024;

    private ApprovalProtocol() {
    }

    public record Request(String clientName, String requestId, byte[] payload) {

        public Request {
            payload = payload == null ? new byte[0] : payload.clone();
        }

        @Override
        public byte[] payload() {
            return payload.clone();
        }
    }

    public record Response(int status, String requestId, byte[] payload) {

        public Response {
            payload = payload == null ? new byte[0] : payload.clone();
        }

        @Override
        public byte[] payload() {
            return payload.clone();
        }
    }

    public static boolean isRequest(byte[] data) {
        return data != null && data.length > 0 && (data[0] & 0xFF) == REQUEST_MAGIC;
    }

    public static boolean isResponse(byte[] data) {
        return data != null && data.length > 0 && (data[0] & 0xFF) == RESPONSE_MAGIC;
    }

    public static String requestKey(SocketAddress client, String requestId) {
        return client + "#" + requestId;
    }

    public static byte[] encodeRequest(String clientName, String requestId, byte[] payload) throws AppException {
        String safeName = clientName == null ? "" : clientName;
        if (requestId == null || requestId.isBlank()) {
            throw new AppException("Mã yêu cầu không được để trống.");
        }
        byte[] body = payload == null ? new byte[0] : payload;
        if (body.length > MAX_PAYLOAD_BYTES) {
            throw new AppException("Nội dung yêu cầu vượt quá giới hạn " + MAX_PAYLOAD_BYTES + " byte.");
        }
        try (ByteArrayOutputStream buffer = new ByteArrayOutputStream(64 + body.length);
                DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeByte(REQUEST_MAGIC);
            writeText(out, safeName, MAX_CLIENT_NAME_BYTES);
            writeText(out, requestId, MAX_REQUEST_ID_BYTES);
            out.write(body);
            out.flush();
            byte[] result = buffer.toByteArray();
            if (result.length > UdpWorkerServer.MAX_DATAGRAM_BYTES) {
                throw new AppException("Gói tin yêu cầu vượt quá kích thước UDP cho phép.");
            }
            return result;
        } catch (IOException e) {
            throw new AppException("Không mã hóa được yêu cầu.", e);
        }
    }

    public static Request decodeRequest(byte[] data) throws AppException {
        if (data == null || data.length < 2 || (data[0] & 0xFF) != REQUEST_MAGIC) {
            throw new AppException("Gói tin không phải yêu cầu hợp lệ.");
        }
        try (java.io.DataInputStream in = new java.io.DataInputStream(
                new java.io.ByteArrayInputStream(data))) {
            in.readUnsignedByte();
            String clientName = readText(in, MAX_CLIENT_NAME_BYTES);
            String requestId = readText(in, MAX_REQUEST_ID_BYTES);
            if (requestId.isBlank()) {
                throw new AppException("Mã yêu cầu không được để trống.");
            }
            byte[] payload = in.readAllBytes();
            if (payload.length > MAX_PAYLOAD_BYTES) {
                throw new AppException("Nội dung yêu cầu vượt quá giới hạn cho phép.");
            }
            return new Request(clientName, requestId, payload);
        } catch (IOException e) {
            throw new AppException("Gói tin yêu cầu bị cắt ngắn hoặc sai định dạng.", e);
        }
    }

    public static byte[] encodePending(String requestId) throws AppException {
        return encodeResponse(STATUS_PENDING, requestId, new byte[0]);
    }

    public static byte[] encodeOk(String requestId, byte[] payload) throws AppException {
        return encodeResponse(STATUS_OK, requestId, payload);
    }

    public static byte[] encodeError(String requestId, String message) throws AppException {
        String safe = message == null || message.isBlank() ? "Lỗi xử lý yêu cầu." : message;
        byte[] payload = safe.getBytes(StandardCharsets.UTF_8);
        if (payload.length > MAX_ERROR_BYTES) {
            payload = UdpText.preview(safe, 500).getBytes(StandardCharsets.UTF_8);
        }
        return encodeResponse(STATUS_ERROR, requestId, payload);
    }

    public static byte[] encodeResponse(int status, String requestId, byte[] payload) throws AppException {
        if (status != STATUS_OK && status != STATUS_ERROR && status != STATUS_PENDING) {
            throw new AppException("Trạng thái phản hồi không hợp lệ.");
        }
        if (requestId == null || requestId.isBlank()) {
            throw new AppException("Mã yêu cầu không được để trống.");
        }
        byte[] body = payload == null ? new byte[0] : payload;
        if (body.length > MAX_PAYLOAD_BYTES) {
            throw new AppException("Nội dung phản hồi vượt quá giới hạn " + MAX_PAYLOAD_BYTES + " byte.");
        }
        try (ByteArrayOutputStream buffer = new ByteArrayOutputStream(64 + body.length);
                DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeByte(RESPONSE_MAGIC);
            out.writeByte(status);
            writeText(out, requestId, MAX_REQUEST_ID_BYTES);
            out.write(body);
            out.flush();
            return buffer.toByteArray();
        } catch (IOException e) {
            throw new AppException("Không mã hóa được phản hồi.", e);
        }
    }

    public static Response decodeResponse(byte[] data) throws AppException {
        if (data == null || data.length < 2 || (data[0] & 0xFF) != RESPONSE_MAGIC) {
            throw new AppException("Gói tin không phải phản hồi hợp lệ.");
        }
        try (java.io.DataInputStream in = new java.io.DataInputStream(
                new java.io.ByteArrayInputStream(data))) {
            in.readUnsignedByte();
            int status = in.readUnsignedByte();
            if (status != STATUS_OK && status != STATUS_ERROR && status != STATUS_PENDING) {
                throw new AppException("Trạng thái phản hồi không hợp lệ.");
            }
            String requestId = readText(in, MAX_REQUEST_ID_BYTES);
            if (requestId.isBlank()) {
                throw new AppException("Mã yêu cầu trong phản hồi không hợp lệ.");
            }
            byte[] payload = in.readAllBytes();
            if (payload.length > MAX_PAYLOAD_BYTES) {
                throw new AppException("Nội dung phản hồi vượt quá giới hạn cho phép.");
            }
            return new Response(status, requestId, payload);
        } catch (IOException e) {
            throw new AppException("Gói tin phản hồi bị cắt ngắn hoặc sai định dạng.", e);
        }
    }

    public static String errorMessage(Response response) throws AppException {
        if (response.status() != STATUS_ERROR) {
            return "";
        }
        String message = UdpText.decode(response.payload(), MAX_ERROR_BYTES, "Thông điệp lỗi quá dài.");
        return message.isBlank() ? "Server báo lỗi." : message;
    }

    private static void writeText(DataOutputStream out, String value, int maxBytes) throws IOException, AppException {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maxBytes) {
            throw new AppException("Chuỗi trong gói tin vượt quá giới hạn " + maxBytes + " byte.");
        }
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readText(java.io.DataInputStream in, int maxBytes) throws IOException, AppException {
        int length = in.readInt();
        if (length < 0 || length > maxBytes) {
            throw new AppException("Độ dài chuỗi trong gói tin không hợp lệ.");
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return UdpText.decode(bytes, maxBytes, "Chuỗi trong gói tin quá dài.");
    }
}
