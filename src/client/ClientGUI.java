package client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import shared.Fraction;
import shared.FractionInterface;

/**
 * Giao dien do hoa cho client: nhap 2 phan so va goi tu xa thu vien o server.
 */
public class ClientGUI extends JFrame {

    private static final long serialVersionUID = 1L;

    private final JTextField txtHost = new JTextField("localhost", 10);
    private final JTextField txtPort = new JTextField("1099", 6);
    private final JTextField txtName = new JTextField("FractionService", 12);

    private final JTextField txtNum1 = new JTextField(5);
    private final JTextField txtDen1 = new JTextField(5);
    private final JTextField txtNum2 = new JTextField(5);
    private final JTextField txtDen2 = new JTextField(5);

    private final JLabel lblResult = new JLabel("-");
    private final JLabel lblStatus = new JLabel("Chua ket noi");

    public ClientGUI() {
        setTitle("Bai 1 - Cong hai phan so (RMI)");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        // Phan ket noi server.
        JPanel pnlConn = new JPanel(new GridBagLayout());
        pnlConn.setBorder(BorderFactory.createTitledBorder("Ket noi server"));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        addField(pnlConn, c, 0, "Host:", txtHost);
        addField(pnlConn, c, 1, "Port:", txtPort);
        addField(pnlConn, c, 2, "Ten thư viện:", txtName);

        // Phan nhap phan so.
        JPanel pnlInput = new JPanel(new GridBagLayout());
        pnlInput.setBorder(BorderFactory.createTitledBorder("Nhap phan so"));
        GridBagConstraints i = new GridBagConstraints();
        i.insets = new Insets(4, 4, 4, 4);
        i.anchor = GridBagConstraints.WEST;

        i.gridx = 0; i.gridy = 0;
        pnlInput.add(new JLabel("Phan so 1:"), i);
        i.gridx = 1; pnlInput.add(txtNum1, i);
        i.gridx = 2; pnlInput.add(new JLabel("/"), i);
        i.gridx = 3; pnlInput.add(txtDen1, i);

        i.gridx = 0; i.gridy = 1;
        pnlInput.add(new JLabel("Phan so 2:"), i);
        i.gridx = 1; pnlInput.add(txtNum2, i);
        i.gridx = 2; pnlInput.add(new JLabel("/"), i);
        i.gridx = 3; pnlInput.add(txtDen2, i);

        // Phan ket qua.
        JPanel pnlResult = new JPanel(new GridBagLayout());
        pnlResult.setBorder(BorderFactory.createTitledBorder("Ket qua"));
        GridBagConstraints r = new GridBagConstraints();
        r.insets = new Insets(4, 4, 4, 4);
        r.anchor = GridBagConstraints.WEST;
        r.gridx = 0; r.gridy = 0;
        lblResult.setFont(lblResult.getFont().deriveFont(Font.BOLD, 20f));
        lblResult.setForeground(new Color(0x1B5E20));
        pnlResult.add(lblResult, r);

        // Nut bam.
        JPanel pnlButtons = new JPanel();
        JButton btnAdd = new JButton("Cong hai phan so");
        JButton btnClear = new JButton("Xoa");
        pnlButtons.add(btnAdd);
        pnlButtons.add(btnClear);

        btnAdd.addActionListener(e -> addFractions());
        btnClear.addActionListener(e -> clearInputs());

        lblStatus.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));

        root.add(pnlConn, BorderLayout.NORTH);
        JPanel center = new JPanel(new BorderLayout(10, 10));
        center.add(pnlInput, BorderLayout.NORTH);
        center.add(pnlResult, BorderLayout.CENTER);
        center.add(pnlButtons, BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);
        root.add(lblStatus, BorderLayout.SOUTH);

        setContentPane(root);
        setMinimumSize(new Dimension(460, 320));
        pack();
        setLocationRelativeTo(null);
    }

    private void addField(JPanel panel, GridBagConstraints c, int row, String label, JTextField field) {
        c.gridx = 0;
        c.gridy = row;
        panel.add(new JLabel(label), c);
        c.gridx = 1;
        c.gridwidth = 2;
        panel.add(field, c);
        c.gridwidth = 1;
    }

    private void addFractions() {
        try {
            int n1 = parseInt(txtNum1.getText(), "tu so 1");
            int d1 = parseInt(txtDen1.getText(), "mau so 1");
            int n2 = parseInt(txtNum2.getText(), "tu so 2");
            int d2 = parseInt(txtDen2.getText(), "mau so 2");

            Fraction f1 = new Fraction(n1, d1);
            Fraction f2 = new Fraction(n2, d2);

            String host = txtHost.getText().trim();
            int port = parseInt(txtPort.getText(), "port");
            String name = txtName.getText().trim();
            if (name.isEmpty()) {
                throw new IllegalArgumentException("Ten thu vien khong duoc rong");
            }

            lblStatus.setText("Dang goi server " + host + ":" + port + "...");
            Registry registry = LocateRegistry.getRegistry(host, port);
            FractionInterface service = (FractionInterface) registry.lookup(name);

            Fraction result = service.add(f1, f2);
            lblResult.setText(f1 + " + " + f2 + " = " + result);
            lblStatus.setText("Ket noi server " + host + ":" + port + " thanh cong");
        } catch (IllegalArgumentException ex) {
            showError("Du lieu nhap sai: " + ex.getMessage());
            lblStatus.setText("Du lieu nhap sai");
        } catch (Exception ex) {
            showError("Loi ket noi/gọi từ xa: " + ex.getMessage());
            lblStatus.setText("Loi: " + ex.getClass().getSimpleName());
        }
    }

    private void clearInputs() {
        txtNum1.setText("");
        txtDen1.setText("");
        txtNum2.setText("");
        txtDen2.setText("");
        lblResult.setText("-");
        lblStatus.setText("Da xoa du lieu nhap");
        txtNum1.requestFocus();
    }

    private int parseInt(String text, String label) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(label + " phai la so nguyen");
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Loi", JOptionPane.ERROR_MESSAGE);
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> new ClientGUI().setVisible(true));
    }
}
