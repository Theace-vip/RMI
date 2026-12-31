package maiquocloi.ui;

import java.awt.*;
import java.awt.event.*;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import maiquocloi.model.Transaction;

final class Ui {
    static final Color BG = new Color(239, 244, 249);
    static final Color NAVY = new Color(19, 39, 61);
    static final Color INK = new Color(32, 49, 67);
    static final Color MUTED = new Color(94, 112, 132);
    static final Color TEAL = new Color(0, 124, 111);
    static final Color RED = new Color(170, 51, 60);
    static final Color BORDER = new Color(217, 226, 235);
    static final Color WHITE = Color.WHITE;
    static final Font FONT = new Font("SansSerif", Font.PLAIN, 14);
    static final Locale VI = new Locale("vi", "VN");

    static void install() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) { UIManager.setLookAndFeel(info.getClassName()); break; }
            }
        } catch (Exception ignored) { }
        UIManager.put("control", BG);
        UIManager.put("Table.font", FONT);
        UIManager.put("TableHeader.font", FONT.deriveFont(Font.BOLD, 12f));
        UIManager.put("OptionPane.messageFont", FONT);
        UIManager.put("OptionPane.buttonFont", FONT);
    }

    static JPanel panel(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    static JPanel card(LayoutManager layout, int padding) {
        JPanel panel = new JPanel(layout);
        panel.setBackground(WHITE);
        panel.setBorder(new CompoundBorder(new LineBorder(BORDER, 1, true), new EmptyBorder(padding, padding, padding, padding)));
        return panel;
    }

    static JPanel column() {
        JPanel panel = panel(new FlowLayout());
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        return panel;
    }

    static JLabel label(String value, float size, boolean bold, Color color) {
        JLabel label = new JLabel(value);
        label.setFont(FONT.deriveFont(bold ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
        return label;
    }

    static JLabel title(String value) { return label(value, 19, true, INK); }
    static JLabel hint(String value) { return label(value, 12, false, MUTED); }

    static JPanel header(String title, String subtitle, JComponent right) {
        JPanel header = new JPanel(new BorderLayout(18, 0));
        header.setBackground(NAVY);
        header.setBorder(new EmptyBorder(19, 26, 19, 26));
        JPanel words = column();
        JLabel kicker = label("MAI QUỐC LỢI   /   ATM RMI", 11, true, new Color(118, 202, 191));
        words.add(kicker);
        words.add(Box.createVerticalStrut(4));
        words.add(label(title, 27, true, WHITE));
        words.add(Box.createVerticalStrut(2));
        words.add(label(subtitle, 12, false, new Color(190, 208, 224)));
        header.add(words, BorderLayout.CENTER);
        if (right != null) header.add(right, BorderLayout.EAST);
        return header;
    }

    static JButton button(String value, Color color) {
        JButton button = new JButton(value);
        button.setFont(FONT.deriveFont(Font.BOLD, 13f));
        button.setForeground(WHITE);
        button.setBackground(color);
        button.setOpaque(true);
        button.setContentAreaFilled(false);
        button.setBorder(new EmptyBorder(10, 15, 10, 15));
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { if (button.isEnabled()) button.setBackground(color.brighter()); }
            @Override public void mouseExited(MouseEvent e) { button.setBackground(color); }
        });
        // Nimbus paints its own backgrounds; custom paint via opaque content is reliable.
        button.setUI(new javax.swing.plaf.basic.BasicButtonUI());
        button.setContentAreaFilled(true);
        return button;
    }

    static JButton secondary(String value) { return button(value, new Color(70, 91, 113)); }

    static void styleField(JTextField field) {
        field.setFont(FONT);
        field.setForeground(INK);
        field.setBackground(WHITE);
        field.setBorder(new CompoundBorder(new LineBorder(BORDER, 1, true), new EmptyBorder(8, 10, 8, 10)));
        field.setPreferredSize(new Dimension(150, 36));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
    }

    static JTextField field(String text) {
        JTextField field = new JTextField(text);
        styleField(field);
        return field;
    }
    static JPasswordField password() {
        JPasswordField field = new JPasswordField();
        styleField(field);
        return field;
    }

    static JPanel formField(String caption, JComponent component) {
        JPanel panel = panel(new BorderLayout(0, 5));
        panel.add(label(caption, 13, true, INK), BorderLayout.NORTH);
        panel.add(component, BorderLayout.CENTER);
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
        return panel;
    }

    static JTable table(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFont(FONT.deriveFont(13f));
        table.setForeground(INK);
        table.setBackground(WHITE);
        table.setRowHeight(32);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setSelectionBackground(new Color(216, 240, 236));
        table.setSelectionForeground(INK);
        table.setGridColor(BORDER);
        table.setShowVerticalLines(false);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(new Dimension(20, 36));
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int col) {
                JLabel label = (JLabel) super.getTableCellRendererComponent(t, value, selected, focus, row, col);
                label.setFont(FONT.deriveFont(Font.BOLD, 12));
                label.setBackground(new Color(232, 239, 245));
                label.setForeground(MUTED);
                label.setBorder(new EmptyBorder(0, 9, 0, 6));
                return label;
            }
        });
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int col) {
                JLabel label = (JLabel) super.getTableCellRendererComponent(t, value, selected, focus, row, col);
                label.setBackground(selected ? new Color(216, 240, 236) : (row % 2 == 0 ? WHITE : new Color(248, 250, 252)));
                label.setForeground(INK);
                label.setBorder(new EmptyBorder(0, 9, 0, 6));
                if ("Gửi tiền".equals(value)) label.setForeground(TEAL);
                else if ("Rút tiền".equals(value)) label.setForeground(RED);
                return label;
            }
        });
        return table;
    }

    static JScrollPane scroll(JTable table) {
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(new LineBorder(BORDER, 1));
        scroll.getViewport().setBackground(WHITE);
        return scroll;
    }

    static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
    }

    static String money(BigDecimal amount) {
        return NumberFormat.getIntegerInstance(VI).format(amount) + " ₫";
    }

    static String rate(BigDecimal rate) {
        return rate.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
    }

    static BigDecimal number(String input, String label) {
        try { return new BigDecimal(input.trim().replace(',', '.')); }
        catch (NumberFormatException ex) { throw new IllegalArgumentException(label + " không hợp lệ. Hãy nhập số không có dấu phân cách hàng nghìn."); }
    }

    static void transactions(DefaultTableModel model, java.util.List<Transaction> list) {
        model.setRowCount(0);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        for (int i = list.size() - 1; i >= 0; i--) {
            Transaction tx = list.get(i);
            model.addRow(new Object[] {tx.getDate().format(fmt), tx.getType() == Transaction.Type.DEPOSIT ? "Gửi tiền" : "Rút tiền", money(tx.getAmount()), money(tx.getBalanceAfter())});
        }
    }

    static void error(Component parent, String msg) {
        JOptionPane.showMessageDialog(parent, msg, "Thông báo", JOptionPane.WARNING_MESSAGE);
    }

    static String message(Throwable ex) {
        return ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
    }

    static JPanel stat(String caption, JLabel value) {
        JPanel card = card(new BorderLayout(0, 7), 14);
        card.add(label(caption, 12, true, MUTED), BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }
}
