package udp.socket.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import udp.socket.common.ApprovalQueue;
import udp.socket.common.UdpText;

/**
 * Danh sách yêu cầu đang chờ người vận hành server duyệt, kèm nút Duyệt / Từ chối.
 */
public final class ApprovalListPanel extends JPanel {

    private static final Color LIST_BG = new Color(0xF8FAFC);

    private final RowsPanel rows = new RowsPanel();
    private final JLabel countBadge = UiKit.badge("0 yêu cầu", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
    private final BiConsumer<String, Boolean> onDecision;

    /**
     * @param onDecision nhận (mã yêu cầu, true = Duyệt / false = Từ chối)
     */
    public ApprovalListPanel(BiConsumer<String, Boolean> onDecision) {
        super(new BorderLayout(0, 6));
        this.onDecision = onDecision;
        setOpaque(false);

        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        header.add(UiKit.sectionLabel("YÊU CẦU CHỜ SERVER DUYỆT"), BorderLayout.WEST);
        header.add(countBadge, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        rows.setBackground(LIST_BG);
        rows.setBorder(new EmptyBorder(8, 8, 8, 8));

        JScrollPane scroll = new JScrollPane(rows);
        scroll.setBorder(new LineBorder(UiKit.BORDER, 1, true));
        scroll.getViewport().setBackground(LIST_BG);
        scroll.setPreferredSize(new Dimension(240, 170));
        scroll.getVerticalScrollBar().setUnitIncrement(14);
        add(scroll, BorderLayout.CENTER);

        setApprovals(List.of());
    }

    /**
     * Cập nhật danh sách yêu cầu đang chờ. Gọi trên luồng giao diện (EDT).
     */
    public void setApprovals(List<ApprovalQueue.View> approvals) {
        rows.removeAll();
        if (approvals == null || approvals.isEmpty()) {
            UiKit.setBadge(countBadge, "0 yêu cầu", UiKit.BADGE_GRAY_BG, UiKit.MUTED);
            JLabel empty = UiKit.subtitle("Không có yêu cầu nào đang chờ duyệt.");
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            empty.setBorder(new EmptyBorder(6, 4, 6, 4));
            rows.add(empty);
        } else {
            UiKit.setBadge(countBadge, approvals.size() + " yêu cầu",
                    UiKit.BADGE_BLUE_BG, UiKit.BADGE_BLUE_FG);
            for (ApprovalQueue.View view : approvals) {
                rows.add(buildRow(view));
                rows.add(Box.createVerticalStrut(8));
            }
        }
        rows.revalidate();
        rows.repaint();
    }

    private JComponent buildRow(ApprovalQueue.View view) {
        JPanel card = new JPanel(new BorderLayout(10, 0));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(UiKit.BORDER, 1, true), new EmptyBorder(8, 10, 8, 10)));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel info = new JPanel();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setOpaque(false);

        JLabel action = new JLabel(view.action());
        action.setFont(UiKit.FONT_BOLD);
        action.setForeground(UiKit.TEXT);
        action.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.add(action);

        JLabel meta = UiKit.subtitle("Client: " + (view.client() == null || view.client().isBlank()
                ? "không rõ" : view.client()) + " · " + view.time());
        meta.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.add(meta);

        JLabel details = UiKit.subtitle(UdpText.preview(view.details(), 110));
        details.setToolTipText(view.details());
        details.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.add(details);

        card.add(info, BorderLayout.CENTER);

        JButton approve = UiKit.button("Duyệt", UiKit.ButtonStyle.SUCCESS);
        JButton reject = UiKit.button("Từ chối", UiKit.ButtonStyle.DANGER);
        approve.addActionListener(event -> decide(approve, reject, view.id(), true));
        reject.addActionListener(event -> decide(approve, reject, view.id(), false));

        JPanel buttons = new JPanel();
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.Y_AXIS));
        buttons.setOpaque(false);
        approve.setAlignmentX(Component.CENTER_ALIGNMENT);
        reject.setAlignmentX(Component.CENTER_ALIGNMENT);
        buttons.add(approve);
        buttons.add(Box.createVerticalStrut(6));
        buttons.add(reject);
        card.add(buttons, BorderLayout.EAST);
        return card;
    }

    private void decide(JButton approve, JButton reject, String id, boolean approved) {
        approve.setEnabled(false);
        reject.setEnabled(false);
        if (onDecision != null) {
            onDecision.accept(id, approved);
        }
    }

    /**
     * Vùng chứa các thẻ yêu cầu, co giãn theo chiều ngang của khung cuộn.
     */
    private static final class RowsPanel extends JPanel implements Scrollable {

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 14;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return Math.max(14, visibleRect.height - 14);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
