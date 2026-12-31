package udp.socket.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * Thanh tiêu đề chung: nền chuyển sắc, tiêu đề, mô tả và nhãn thông tin bên phải.
 */
public final class AppHeader extends JPanel {

    private final JLabel rightLabel;

    public AppHeader(String titleText, String subtitleText, String rightText) {
        super(new BorderLayout());
        setOpaque(true);
        setBorder(new EmptyBorder(14, 22, 14, 22));

        JPanel textPanel = new JPanel();
        textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
        textPanel.setOpaque(false);

        JLabel title = new JLabel(titleText);
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));
        title.setForeground(Color.WHITE);
        title.setAlignmentX(LEFT_ALIGNMENT);
        textPanel.add(title);
        textPanel.add(Box.createVerticalStrut(2));

        JLabel subtitle = new JLabel(subtitleText);
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        subtitle.setForeground(new Color(0xDBEAFE));
        subtitle.setAlignmentX(LEFT_ALIGNMENT);
        textPanel.add(subtitle);

        add(textPanel, BorderLayout.WEST);

        rightLabel = new JLabel(rightText == null ? "" : rightText);
        rightLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        rightLabel.setForeground(new Color(0xBFDBFE));
        add(rightLabel, BorderLayout.EAST);
    }

    public void setRightText(String text) {
        rightLabel.setText(text == null ? "" : text);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setPaint(UiKit.headerGradient(getWidth()));
        g2.fillRect(0, 0, getWidth(), getHeight());
        g2.dispose();
    }
}
