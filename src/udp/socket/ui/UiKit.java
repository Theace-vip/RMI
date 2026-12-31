package udp.socket.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

/**
 * Bộ thành phần giao diện dùng chung: màu sắc, font, nút, thẻ, ô nhập, nhật ký.
 */
public final class UiKit {

    public static final Color BG = new Color(0xF3F6FB);
    public static final Color CARD = Color.WHITE;
    public static final Color BORDER = new Color(0xD8E1EE);
    public static final Color TEXT = new Color(0x0F172A);
    public static final Color MUTED = new Color(0x64748B);
    public static final Color PRIMARY = new Color(0x2563EB);
    public static final Color SOFT_BLUE = new Color(0xEFF6FF);
    public static final Color LOG_BG = new Color(0x0F172A);
    public static final Color LOG_FG = new Color(0xE2E8F0);

    public static final Color BADGE_GRAY_BG = new Color(0xE2E8F0);
    public static final Color BADGE_GREEN_BG = new Color(0xD1FAE5);
    public static final Color BADGE_GREEN_FG = new Color(0x047857);
    public static final Color BADGE_RED_BG = new Color(0xFEE2E2);
    public static final Color BADGE_RED_FG = new Color(0xB91C1C);
    public static final Color BADGE_BLUE_BG = new Color(0xDBEAFE);
    public static final Color BADGE_BLUE_FG = new Color(0x1D4ED8);
    public static final Color DANGER_BG = new Color(0xFEE2E2);
    public static final Color DANGER_FG = new Color(0xB91C1C);

    public static final Font FONT_PLAIN = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 12);
    public static final Font FONT_LOG = new Font("Consolas", Font.PLAIN, 12);

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public enum ButtonStyle {
        PRIMARY, SECONDARY, DANGER, SUCCESS
    }

    private UiKit() {
    }

    // ------------------------------------------------------------------ look and feel

    public static void installLookAndFeel() {
        try {
            UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
        } catch (Exception ignored) {
            // Dùng giao diện mặc định nếu Nimbus không khả dụng.
        }
        UIManager.put("nimbusBase", PRIMARY);
        UIManager.put("nimbusOrange", PRIMARY);
        UIManager.put("nimbusSelectionBackground", PRIMARY);
        UIManager.put("nimbusSelectedText", Color.WHITE);
        UIManager.put("nimbusBlueGrey", new Color(0xDCE3F0));
        UIManager.put("control", new Color(0xF8FAFC));
        UIManager.put("info", SOFT_BLUE);
        UIManager.put("nimbusLightBackground", Color.WHITE);
        UIManager.put("text", TEXT);
        UIManager.put("defaultFont", FONT_PLAIN);
        UIManager.put("OptionPane.messageFont", FONT_PLAIN);
        UIManager.put("OptionPane.buttonFont", FONT_PLAIN);
    }

    // ------------------------------------------------------------------ buttons

    public static JButton button(String text, ButtonStyle style) {
        return switch (style) {
            case PRIMARY -> new AppButton(text, PRIMARY, Color.WHITE);
            case SECONDARY -> new AppButton(text, new Color(0xE2E8F0), TEXT);
            case DANGER -> new AppButton(text, DANGER_BG, DANGER_FG);
            case SUCCESS -> new AppButton(text, new Color(0x059669), Color.WHITE);
        };
    }

    public static final class AppButton extends JButton {

        private static final Color DISABLED_BG = new Color(0xE2E8F0);
        private static final Color DISABLED_FG = new Color(0x94A3B8);

        private AppButton(String text, Color background, Color foreground) {
            super(text);
            setFont(FONT_BOLD);
            setForeground(foreground);
            setBackground(background);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setBorder(new EmptyBorder(8, 16, 8, 16));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            setCursor(Cursor.getPredefinedCursor(enabled ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        }

        @Override
        public Color getForeground() {
            return isEnabled() ? super.getForeground() : DISABLED_FG;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = getBackground();
            if (!isEnabled()) {
                fill = DISABLED_BG;
            } else if (getModel().isPressed()) {
                fill = mix(fill, Color.BLACK, 0.18f);
            } else if (getModel().isRollover()) {
                fill = mix(fill, Color.WHITE, 0.14f);
            }
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
            g2.dispose();
            super.paintComponent(g);
        }

        private static Color mix(Color base, Color other, float weight) {
            int red = Math.round(base.getRed() * (1 - weight) + other.getRed() * weight);
            int green = Math.round(base.getGreen() * (1 - weight) + other.getGreen() * weight);
            int blue = Math.round(base.getBlue() * (1 - weight) + other.getBlue() * weight);
            return new Color(clamp(red), clamp(green), clamp(blue));
        }

        private static int clamp(int value) {
            return Math.max(0, Math.min(255, value));
        }
    }

    // ------------------------------------------------------------------ labels and badges

    public static JLabel title(String text) {
        JLabel label = new JLabel(text);
        label.setFont(FONT_PLAIN.deriveFont(Font.BOLD, 16f));
        label.setForeground(TEXT);
        return label;
    }

    public static JLabel subtitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(FONT_SMALL);
        label.setForeground(MUTED);
        return label;
    }

    public static JLabel fieldLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(FONT_SMALL);
        label.setForeground(MUTED);
        return label;
    }

    public static JLabel sectionLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(FONT_SMALL.deriveFont(Font.BOLD, 12f));
        label.setForeground(new Color(0x334155));
        return label;
    }

    public static JLabel badge(String text, Color background, Color foreground) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(FONT_SMALL.deriveFont(Font.BOLD, 12f));
        label.setOpaque(true);
        label.setBackground(background);
        label.setForeground(foreground);
        label.setBorder(new EmptyBorder(4, 10, 4, 10));
        return label;
    }

    public static void setBadge(JLabel badge, String text, Color background, Color foreground) {
        badge.setText(text);
        badge.setBackground(background);
        badge.setForeground(foreground);
    }

    public static JLabel hint(String html) {
        JLabel label = new JLabel("<html><body style='width: 330px; color: #64748B;'>" + html + "</body></html>");
        label.setFont(FONT_SMALL);
        label.setForeground(MUTED);
        return label;
    }

    // ------------------------------------------------------------------ inputs

    public static JTextField textField(String value) {
        JTextField field = new JTextField(value == null ? "" : value);
        field.setFont(FONT_PLAIN);
        field.setForeground(TEXT);
        field.setCaretColor(TEXT);
        field.setBackground(Color.WHITE);
        Border normal = BorderFactory.createCompoundBorder(
                new LineBorder(BORDER, 1, true), new EmptyBorder(6, 8, 6, 8));
        Border focused = BorderFactory.createCompoundBorder(
                new LineBorder(PRIMARY, 1, true), new EmptyBorder(6, 8, 6, 8));
        field.setBorder(normal);
        field.setPreferredSize(new Dimension(120, 34));
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                field.setBorder(focused);
            }

            @Override
            public void focusLost(FocusEvent e) {
                field.setBorder(normal);
            }
        });
        return field;
    }

    public static void styleCombo(JComboBox<?> combo) {
        combo.setFont(FONT_PLAIN);
        combo.setForeground(TEXT);
        combo.setBackground(Color.WHITE);
        combo.setPreferredSize(new Dimension(150, 34));
    }

    public static JSpinner workerSpinner(int initialValue) {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(initialValue, 1, 32, 1));
        spinner.setFont(FONT_PLAIN);
        if (spinner.getEditor() instanceof JSpinner.NumberEditor numberEditor) {
            JTextField editor = numberEditor.getTextField();
            editor.setFont(FONT_PLAIN);
            editor.setForeground(TEXT);
            editor.setBackground(Color.WHITE);
        }
        spinner.setPreferredSize(new Dimension(90, 34));
        return spinner;
    }

    // ------------------------------------------------------------------ containers

    public static JPanel transparentPanel() {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        return panel;
    }

    /**
     * Tạo một hàng gồm các cặp (nhãn, thành phần). Các ô nhập co giãn theo chiều ngang.
     */
    public static JPanel row(Object... labelComponentPairs) {
        if (labelComponentPairs.length % 2 != 0) {
            throw new IllegalArgumentException("Cần các cặp nhãn và thành phần.");
        }
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setOpaque(false);
        for (int index = 0; index < labelComponentPairs.length; index += 2) {
            GridBagConstraints labelConstraints = new GridBagConstraints();
            labelConstraints.gridx = index;
            labelConstraints.gridy = 0;
            labelConstraints.weightx = 0;
            labelConstraints.anchor = GridBagConstraints.WEST;
            labelConstraints.insets = new Insets(0, 0, 8, 8);
            JLabel label = fieldLabel(String.valueOf(labelComponentPairs[index]));
            panel.add(label, labelConstraints);

            GridBagConstraints fieldConstraints = new GridBagConstraints();
            fieldConstraints.gridx = index + 1;
            fieldConstraints.gridy = 0;
            fieldConstraints.weightx = 1;
            fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
            fieldConstraints.anchor = GridBagConstraints.WEST;
            int rightGap = (index + 2 < labelComponentPairs.length) ? 14 : 0;
            fieldConstraints.insets = new Insets(0, 0, 8, rightGap);
            panel.add((Component) labelComponentPairs[index + 1], fieldConstraints);
        }
        return panel;
    }

    /**
     * Tạo các cột bằng nhau, mỗi cột có nhãn ở trên và thành phần ở dưới.
     */
    public static JPanel columns(Object... labelComponentPairs) {
        if (labelComponentPairs.length % 2 != 0 || labelComponentPairs.length == 0) {
            throw new IllegalArgumentException("Cần các cặp nhãn và thành phần.");
        }
        int columnCount = labelComponentPairs.length / 2;
        JPanel panel = new JPanel(new GridLayout(1, columnCount, 10, 0));
        panel.setOpaque(false);
        for (int index = 0; index < labelComponentPairs.length; index += 2) {
            JPanel column = new JPanel(new java.awt.BorderLayout(0, 5));
            column.setOpaque(false);
            JLabel label = fieldLabel(String.valueOf(labelComponentPairs[index]));
            label.setBorder(new EmptyBorder(0, 1, 0, 0));
            column.add(label, java.awt.BorderLayout.NORTH);
            column.add((Component) labelComponentPairs[index + 1], java.awt.BorderLayout.CENTER);
            panel.add(column);
        }
        return panel;
    }

    public static JPanel buttonRow(JButton... buttons) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        panel.setOpaque(false);
        for (JButton button : buttons) {
            panel.add(button);
        }
        return panel;
    }

    public static JPanel vertical(Component... components) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        for (Component component : components) {
            if (component instanceof JComponent swingComponent) {
                swingComponent.setAlignmentX(Component.LEFT_ALIGNMENT);
            }
            panel.add(component);
        }
        return panel;
    }

    public static Component vgap(int height) {
        return Box.createVerticalStrut(height);
    }

    /**
     * Thẻ nội dung: tiêu đề (kèm mô tả, huy hiệu bên phải) và phần nội dung.
     */
    public static JPanel card(String titleText, String subtitleText, JComponent rightComponent,
            JComponent content) {
        JPanel header = new JPanel(new java.awt.BorderLayout(8, 0));
        header.setOpaque(false);

        JPanel textPanel = new JPanel();
        textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
        textPanel.setOpaque(false);
        JLabel titleLabel = title(titleText);
        titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        textPanel.add(titleLabel);
        if (subtitleText != null && !subtitleText.isBlank()) {
            textPanel.add(Box.createVerticalStrut(2));
            JLabel subtitleLabel = subtitle(subtitleText);
            subtitleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            textPanel.add(subtitleLabel);
        }
        header.add(textPanel, java.awt.BorderLayout.WEST);

        if (rightComponent != null) {
            JPanel rightWrapper = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            rightWrapper.setOpaque(false);
            rightWrapper.add(rightComponent);
            header.add(rightWrapper, java.awt.BorderLayout.EAST);
        }

        JPanel card = new JPanel(new java.awt.BorderLayout(0, 12));
        card.setBackground(CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(BORDER, 1, true), new EmptyBorder(14, 16, 14, 16)));
        card.add(header, java.awt.BorderLayout.NORTH);
        card.add(content, java.awt.BorderLayout.CENTER);
        return card;
    }

    // ------------------------------------------------------------------ log and result areas

    public static JTextArea logArea() {
        JTextArea area = new JTextArea(6, 20);
        area.setEditable(false);
        area.setFont(FONT_LOG);
        area.setBackground(LOG_BG);
        area.setForeground(LOG_FG);
        area.setCaretColor(LOG_FG);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBorder(new EmptyBorder(9, 10, 9, 10));
        return area;
    }

    public static JScrollPane logScroll(JTextArea area) {
        JScrollPane scrollPane = new JScrollPane(area);
        scrollPane.setBorder(new LineBorder(new Color(0x1E293B), 1, true));
        scrollPane.getViewport().setBackground(LOG_BG);
        scrollPane.setPreferredSize(new Dimension(200, 150));
        return scrollPane;
    }

    public static JPanel logPanel(String titleText, JTextArea area) {
        JPanel panel = new JPanel(new java.awt.BorderLayout(0, 6));
        panel.setOpaque(false);
        panel.add(sectionLabel(titleText), java.awt.BorderLayout.NORTH);
        panel.add(logScroll(area), java.awt.BorderLayout.CENTER);
        return panel;
    }

    public static JProgressBar progressBar(String initialText) {
        JProgressBar progress = new JProgressBar(0, 100);
        progress.setValue(0);
        progress.setStringPainted(true);
        progress.setString(initialText);
        progress.setFont(FONT_SMALL.deriveFont(Font.BOLD, 12f));
        progress.setPreferredSize(new Dimension(180, 22));
        progress.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        return progress;
    }

    public static JPanel actionWithProgress(JButton button, JProgressBar progress) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        panel.setOpaque(false);
        button.setAlignmentY(Component.CENTER_ALIGNMENT);
        progress.setAlignmentY(Component.CENTER_ALIGNMENT);
        Dimension buttonSize = button.getPreferredSize();
        button.setMaximumSize(buttonSize);
        panel.add(button);
        panel.add(Box.createHorizontalStrut(10));
        panel.add(progress);
        return panel;
    }

    public static JTextArea resultArea() {
        JTextArea area = new JTextArea(3, 20);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(FONT_PLAIN.deriveFont(Font.BOLD, 15f));
        area.setForeground(new Color(0x1E3A8A));
        area.setBackground(SOFT_BLUE);
        area.setBorder(new EmptyBorder(9, 11, 9, 11));
        return area;
    }

    public static JScrollPane resultScroll(JTextArea area) {
        JScrollPane scrollPane = new JScrollPane(area);
        scrollPane.setBorder(new LineBorder(new Color(0xBFDBFE), 1, true));
        scrollPane.getViewport().setBackground(SOFT_BLUE);
        scrollPane.setPreferredSize(new Dimension(200, 86));
        return scrollPane;
    }

    public static void setResult(JTextArea area, String text, boolean error) {
        Color background = error ? new Color(0xFEF2F2) : SOFT_BLUE;
        Color foreground = error ? new Color(0xB91C1C) : new Color(0x1E3A8A);
        area.setBackground(background);
        area.setForeground(foreground);
        if (area.getParent() instanceof JViewport viewport) {
            viewport.setBackground(background);
        }
        area.setText(text);
        area.setCaretPosition(0);
    }

    public static void appendLog(JTextArea area, String message) {
        String time = LocalTime.now().format(TIME_FORMAT);
        area.append("[" + time + "] " + message + "\n");
        area.setCaretPosition(area.getDocument().getLength());
    }

    // ------------------------------------------------------------------ misc

    /**
     * Trả về cổng hợp lệ, hoặc -1 nếu văn bản không phải số cổng 1..65535.
     */
    public static int parsePort(String text) {
        if (text == null) {
            return -1;
        }
        try {
            int port = Integer.parseInt(text.trim());
            return (port >= 1 && port <= 65535) ? port : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static String portError(String text) {
        return "Cổng \"" + (text == null ? "" : text.trim()) + "\" không hợp lệ. Hãy nhập số từ 1 đến 65535.";
    }

    static GradientPaint headerGradient(int width) {
        return new GradientPaint(0, 0, new Color(0x1E3A8A), width, 0, new Color(0x2563EB));
    }
}
