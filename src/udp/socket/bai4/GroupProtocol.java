package udp.socket.bai4;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import udp.socket.common.AppException;
import udp.socket.common.UdpText;

/**
 * Định dạng gói tin Bài 4: nhóm multicast mô phỏng qua server.
 *
 * Tailscale không truyền gói tin IP multicast, nên địa chỉ nhóm và cổng nhóm chỉ
 * được dùng làm định danh phòng. Client gửi yêu cầu tới server; sau khi người vận
 * hành duyệt, server chuyển thông điệp tới từng thành viên bằng UDP unicast.
 *
 * Yêu cầu (payload trong khung ApprovalProtocol):
 * - 1 JOIN  [1][text địa chỉ nhóm][int cổng nhóm]
 * - 2 SEND  [2][text nội dung]
 * - 3 LEAVE [3]
 *
 * Thông điệp server đẩy tới thành viên:
 * - 0x47 PUSH [0x47][text địa chỉ nhóm][int cổng nhóm][text tên người gửi]
 *             [text địa chỉ người gửi][int cổng người gửi][text nội dung]
 */
public final class GroupProtocol {

    public static final int REQUEST_JOIN = 1;
    public static final int REQUEST_SEND = 2;
    public static final int REQUEST_LEAVE = 3;
    public static final int PUSH_MESSAGE = 0x47;

    public static final int MAX_MESSAGE_BYTES = 4096;
    public static final int MAX_GROUP_TEXT_BYTES = 64;
    public static final int MAX_SENDER_NAME_BYTES = 160;
    public static final int MAX_ADDRESS_TEXT_BYTES = 64;
    public static final int MAX_DATAGRAM_BYTES = 16 * 1024;
    public static final int MAX_SERVER_MESSAGE_BYTES = 1024;

    private GroupProtocol() {
    }

    public record JoinRequest(String groupAddress, int groupPort) {
    }

    public record SendRequest(String text) {
    }

    public record Push(String groupAddress, int groupPort, String senderName, String senderAddress,
            int senderPort, String text) {
    }

    public static int requestType(byte[] payload) {
        if (payload == null || payload.length == 0) {
            return -1;
        }
        return payload[0] & 0xFF;
    }

    public static boolean isPush(byte[] data) {
        return data != null && data.length > 0 && (data[0] & 0xFF) == PUSH_MESSAGE;
    }

    /**
     * Kiểm tra và chuẩn hóa địa chỉ nhóm multicast IPv4 (224.0.0.0 đến 239.255.255.255).
     */
    public static String normalizeMulticastGroup(String groupAddress) throws AppException {
        if (groupAddress == null || groupAddress.isBlank()) {
            throw new AppException("Địa chỉ nhóm multicast không được để trống.");
        }
        String trimmed = groupAddress.trim();
        InetAddress resolved;
        try {
            resolved = InetAddress.getByName(trimmed);
        } catch (UnknownHostException e) {
            throw new AppException("Địa chỉ nhóm không hợp lệ: \"" + trimmed + "\".");
        }
        if (!(resolved instanceof Inet4Address)) {
            throw new AppException("Chỉ hỗ trợ địa chỉ multicast IPv4 (224.0.0.0 đến 239.255.255.255).");
        }
        if (!resolved.isMulticastAddress()) {
            throw new AppException("Địa chỉ \"" + resolved.getHostAddress()
                    + "\" không phải địa chỉ multicast IPv4 hợp lệ.");
        }
        return resolved.getHostAddress();
    }

    public static void requireValidGroupPort(int groupPort) throws AppException {
        if (groupPort < 1 || groupPort > 65535) {
            throw new AppException("Cổng nhóm phải nằm trong khoảng 1 đến 65535.");
        }
    }

    // ------------------------------------------------------------------ requests

    public static byte[] encodeJoin(String groupAddress, int groupPort) throws AppException {
        String group = normalizeMulticastGroup(groupAddress);
        requireValidGroupPort(groupPort);
        return encode(REQUEST_JOIN, out -> {
            writeText(out, group, MAX_GROUP_TEXT_BYTES);
            out.writeInt(groupPort);
        });
    }

    public static JoinRequest decodeJoin(byte[] payload) throws AppException {
        DataInputStream in = begin(payload, REQUEST_JOIN);
        try {
            String group = readText(in, MAX_GROUP_TEXT_BYTES);
            int port = in.readInt();
            requireEnd(in);
            return new JoinRequest(group, port);
        } catch (IOException e) {
            throw malformed();
        }
    }

    public static byte[] encodeSend(String text) throws AppException {
        if (text == null || text.isEmpty()) {
            throw new AppException("Thông điệp không được để trống.");
        }
        return encode(REQUEST_SEND, out -> writeText(out, text, MAX_MESSAGE_BYTES));
    }

    public static SendRequest decodeSend(byte[] payload) throws AppException {
        DataInputStream in = begin(payload, REQUEST_SEND);
        try {
            String text = readText(in, MAX_MESSAGE_BYTES);
            requireEnd(in);
            return new SendRequest(text);
        } catch (IOException e) {
            throw malformed();
        }
    }

    public static byte[] encodeLeave() throws AppException {
        return encode(REQUEST_LEAVE, out -> {
        });
    }

    public static void decodeLeave(byte[] payload) throws AppException {
        DataInputStream in = begin(payload, REQUEST_LEAVE);
        try {
            requireEnd(in);
        } catch (IOException e) {
            throw malformed();
        }
    }

    // ------------------------------------------------------------------ server push

    public static byte[] encodePush(String groupAddress, int groupPort, String senderName,
            String senderAddress, int senderPort, String text) throws AppException {
        String group = normalizeMulticastGroup(groupAddress);
        requireValidGroupPort(groupPort);
        if (text == null || text.isEmpty()) {
            throw new AppException("Thông điệp không được để trống.");
        }
        return encode(PUSH_MESSAGE, out -> {
            writeText(out, group, MAX_GROUP_TEXT_BYTES);
            out.writeInt(groupPort);
            writeText(out, senderName == null ? "" : senderName, MAX_SENDER_NAME_BYTES);
            writeText(out, senderAddress == null ? "" : senderAddress, MAX_ADDRESS_TEXT_BYTES);
            out.writeInt(senderPort);
            writeText(out, text, MAX_MESSAGE_BYTES);
        });
    }

    public static Push decodePush(byte[] data) throws AppException {
        DataInputStream in = begin(data, PUSH_MESSAGE);
        try {
            String group = readText(in, MAX_GROUP_TEXT_BYTES);
            int groupPort = in.readInt();
            String senderName = readText(in, MAX_SENDER_NAME_BYTES);
            String senderAddress = readText(in, MAX_ADDRESS_TEXT_BYTES);
            int senderPort = in.readInt();
            String text = readText(in, MAX_MESSAGE_BYTES);
            requireEnd(in);
            return new Push(group, groupPort, senderName, senderAddress, senderPort, text);
        } catch (IOException e) {
            throw malformed();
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
            byte[] result = buffer.toByteArray();
            if (result.length > MAX_DATAGRAM_BYTES) {
                throw new AppException("Gói tin nhóm vượt quá kích thước UDP cho phép.");
            }
            return result;
        } catch (IOException e) {
            throw new AppException("Không mã hóa được gói tin nhóm.", e);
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
                throw new AppException("Loại gói tin nhóm không đúng: nhận " + type
                        + ", mong đợi " + expectedType + ".");
            }
            return in;
        } catch (IOException e) {
            throw malformed();
        }
    }

    private static void requireEnd(DataInputStream in) throws IOException, AppException {
        if (in.read() != -1) {
            throw new AppException("Gói tin nhóm có dữ liệu thừa.");
        }
    }

    private static AppException malformed() {
        return new AppException("Gói tin nhóm bị cắt ngắn hoặc sai định dạng.");
    }

    private static void writeText(DataOutputStream out, String value, int maxBytes) throws IOException, AppException {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maxBytes) {
            throw new AppException("Nội dung vượt quá giới hạn " + maxBytes + " byte UTF-8.");
        }
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readText(DataInputStream in, int maxBytes) throws IOException, AppException {
        int length = in.readInt();
        if (length < 0 || length > maxBytes) {
            throw new AppException("Độ dài chuỗi trong gói tin nhóm không hợp lệ.");
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return UdpText.decode(bytes, maxBytes, "Chuỗi trong gói tin nhóm quá dài.");
    }
}
