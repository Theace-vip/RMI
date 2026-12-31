package udp.socket.common;

import java.util.List;

/**
 * Nguồn yêu cầu chờ duyệt để giao diện server hiển thị và ra quyết định.
 */
public interface ApprovalProvider {

    List<ApprovalQueue.View> pendingApprovals();

    void decideApproval(String id, boolean approved);
}
