package udp.socket.bai4;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import udp.socket.common.AppException;
import udp.socket.common.ApprovalProtocol;
import udp.socket.common.ApprovalUdpServer;
import udp.socket.common.UdpText;
import udp.socket.common.UdpWorkerServer;

/**
 * Server Bài 4: nhóm multicast mô phỏng qua server (Tailscale không truyền IP multicast).
 *
 * - Địa chỉ nhóm và cổng nhóm là định danh phòng logic; server chỉ nhận đúng phòng
 *   đã cấu hình.
 * - Tham gia, gửi, rời nhóm đều là yêu cầu chờ người vận hành duyệt.
 * - Sau khi duyệt SEND, server đẩy thông điệp bằng UDP unicast tới mọi thành viên
 *   (kể cả người gửi).
 */
public final class GroupServer extends ApprovalUdpServer<GroupServer.GroupJob> {

    public interface Listener extends UdpWorkerServer.Listener {
        default void onMembersChanged() {
        }
    }

    public static final String ACTION_JOIN = "Tham gia nhóm";
    public static final String ACTION_SEND = "Gửi thông điệp nhóm";
    public static final String ACTION_LEAVE = "Rời nhóm";

    public sealed interface GroupJob permits JoinJob, SendJob, LeaveJob {
    }

    public record JoinJob(SocketAddress client, String clientName, String groupAddress, int groupPort)
            implements GroupJob {
    }

    public record SendJob(SocketAddress client, Member sender, String groupAddress, int groupPort,
            String text) implements GroupJob {
    }

    public record LeaveJob(SocketAddress client, String groupAddress, int groupPort) implements GroupJob {
    }

    public record Member(SocketAddress address, String name, long joinedAt) {
    }

    private final String groupAddress;
    private final int groupPort;
    private final Listener groupListener;
    private final ConcurrentHashMap<SocketAddress, Member> members = new ConcurrentHashMap<>();

    public GroupServer(InetAddress bindAddress, int port, int workerCount, String groupAddress,
            int groupPort, Listener listener) {
        super(bindAddress, port, workerCount, Objects.requireNonNull(listener, "listener"));
        try {
            this.groupAddress = GroupProtocol.normalizeMulticastGroup(groupAddress);
            GroupProtocol.requireValidGroupPort(groupPort);
        } catch (AppException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        this.groupPort = groupPort;
        this.groupListener = listener;
    }

    public String getGroupAddress() {
        return groupAddress;
    }

    public int getGroupPort() {
        return groupPort;
    }

    public String groupLabel() {
        return groupAddress + ":" + groupPort;
    }

    public List<Member> membersSnapshot() {
        List<Member> list = new ArrayList<>(members.values());
        list.sort(Comparator.comparingLong(Member::joinedAt));
        return list;
    }

    // ------------------------------------------------------------------ describe / execute (duyệt)

    @Override
    protected JobSpec<GroupJob> describeJob(ApprovalProtocol.Request request, SocketAddress client)
            throws AppException {
        byte[] payload = request.payload();
        int type = GroupProtocol.requestType(payload);
        switch (type) {
            case GroupProtocol.REQUEST_JOIN -> {
                GroupProtocol.JoinRequest join = GroupProtocol.decodeJoin(payload);
                String group = GroupProtocol.normalizeMulticastGroup(join.groupAddress());
                GroupProtocol.requireValidGroupPort(join.groupPort());
                if (!group.equals(groupAddress) || join.groupPort() != groupPort) {
                    throw new AppException("Nhóm " + group + ":" + join.groupPort()
                            + " không khớp phòng của server (" + groupLabel() + ").");
                }
                String name = request.clientName() == null || request.clientName().isBlank()
                        ? "client"
                        : request.clientName();
                return new JobSpec<>(ACTION_JOIN, "Nhóm " + groupLabel() + " · "
                        + describeClient(client), new JoinJob(client, name, group, groupPort));
            }
            case GroupProtocol.REQUEST_SEND -> {
                GroupProtocol.SendRequest send = GroupProtocol.decodeSend(payload);
                if (send.text().isBlank()) {
                    throw new AppException("Thông điệp không được để trống.");
                }
                Member member = members.get(client);
                if (member == null) {
                    throw new AppException("Bạn chưa tham gia nhóm " + groupLabel()
                            + ". Hãy gửi yêu cầu tham gia và chờ server duyệt trước.");
                }
                return new JobSpec<>(ACTION_SEND, "Nhóm " + groupLabel() + " · \""
                        + UdpText.preview(send.text(), 160) + "\"",
                        new SendJob(client, member, groupAddress, groupPort, send.text()));
            }
            case GroupProtocol.REQUEST_LEAVE -> {
                GroupProtocol.decodeLeave(payload);
                Member member = members.get(client);
                if (member == null) {
                    throw new AppException("Bạn không ở trong nhóm " + groupLabel() + ".");
                }
                return new JobSpec<>(ACTION_LEAVE, "Nhóm " + groupLabel() + " · "
                        + describeClient(client), new LeaveJob(client, groupAddress, groupPort));
            }
            default -> throw new AppException("Yêu cầu nhóm không hợp lệ.");
        }
    }

    @Override
    protected byte[] executeApproved(GroupJob job) throws AppException {
        if (job instanceof JoinJob join) {
            Member member = new Member(join.client(), join.clientName(), System.currentTimeMillis());
            members.put(join.client(), member);
            log("Thành viên " + memberLabel(member) + " đã tham gia nhóm " + groupLabel()
                    + " (tổng " + members.size() + " thành viên).");
            groupListener.onMembersChanged();
            return serverText("Đã tham gia nhóm " + groupLabel() + " (mô phỏng multicast qua server).");
        }
        if (job instanceof SendJob send) {
            if (!members.containsKey(send.client())) {
                throw new AppException("Bạn không còn ở trong nhóm " + groupLabel()
                        + ". Hãy tham gia lại.");
            }
            String senderAddress = hostAddress(send.client());
            int senderPort = portOf(send.client());
            byte[] push = GroupProtocol.encodePush(send.groupAddress(), send.groupPort(),
                    send.sender().name(), senderAddress, senderPort, send.text());
            DatagramSocket socket = serverSocket();
            int delivered = 0;
            if (socket != null && !socket.isClosed()) {
                for (Member member : membersSnapshot()) {
                    try {
                        send(socket, push, member.address());
                        delivered++;
                    } catch (IOException e) {
                        log("Không gửi được thông điệp nhóm tới " + memberLabel(member) + ": "
                                + UdpText.errorMessage(e));
                    }
                }
            }
            log("Đã chuyển thông điệp nhóm từ " + memberLabel(send.sender()) + " tới " + delivered
                    + " thành viên: \"" + UdpText.preview(send.text(), 100) + "\"");
            return serverText("Đã gửi tới " + delivered + " thành viên trong nhóm " + groupLabel() + ".");
        }
        if (job instanceof LeaveJob leave) {
            Member removed = members.remove(leave.client());
            if (removed != null) {
                log("Thành viên " + memberLabel(removed) + " đã rời nhóm " + groupLabel()
                        + " (còn " + members.size() + " thành viên).");
                groupListener.onMembersChanged();
            }
            return serverText("Đã rời nhóm " + groupLabel() + ".");
        }
        throw new AppException("Loại yêu cầu nhóm không hỗ trợ.");
    }

    @Override
    public void close() {
        boolean hadMembers = !members.isEmpty();
        members.clear();
        if (hadMembers) {
            groupListener.onMembersChanged();
        }
        super.close();
    }

    // ------------------------------------------------------------------ support

    private static byte[] serverText(String message) {
        return message.getBytes(StandardCharsets.UTF_8);
    }

    private static String memberLabel(Member member) {
        return member.name() + " (" + describeClient(member.address()) + ")";
    }

    private static String hostAddress(SocketAddress address) {
        if (address instanceof InetSocketAddress inet) {
            return inet.getAddress().getHostAddress();
        }
        return String.valueOf(address);
    }

    private static int portOf(SocketAddress address) {
        if (address instanceof InetSocketAddress inet) {
            return inet.getPort();
        }
        return 0;
    }
}
