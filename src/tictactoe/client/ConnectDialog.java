package tictactoe.client;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Window;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

import tictactoe.common.Protocol;

/** Modal dialog asking for server host, port and player name. */
public class ConnectDialog extends JDialog {

    /** The values entered by the user. */
    public static final class ConnectInfo {
        public final String host;
        public final int port;
        public final String name;

        public ConnectInfo(String host, int port, String name) {
            this.host = host;
            this.port = port;
            this.name = name;
        }
    }

    private final JTextField hostField;
    private final JTextField portField;
    private final JTextField nameField;
    private ConnectInfo result;

    public ConnectDialog(Window owner, String host, int port, String name) {
        super(owner, "Connect to Tic-Tac-Toe server", ModalityType.APPLICATION_MODAL);
        hostField = new JTextField(host, 16);
        portField = new JTextField(String.valueOf(port), 6);
        nameField = new JTextField(name, 16);

        JPanel form = new JPanel(new GridLayout(3, 2, 6, 6));
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 6, 12));
        form.add(new JLabel("Server host:"));
        form.add(hostField);
        form.add(new JLabel("Port:"));
        form.add(portField);
        form.add(new JLabel("Your name:"));
        form.add(nameField);

        JButton ok = new JButton("Connect");
        JButton cancel = new JButton("Cancel");
        ok.addActionListener(e -> onOk());
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancel);
        buttons.add(ok);

        getContentPane().add(form, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(ok);
        pack();
        setLocationRelativeTo(owner);
    }

    private void onOk() {
        String host = hostField.getText().trim();
        String name = nameField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Port must be a number between 1 and 65535.",
                    "Invalid port", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (host.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please enter the server host (e.g. localhost).",
                    "Missing host", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!Protocol.isValidName(name)) {
            JOptionPane.showMessageDialog(this,
                    "Name must be 1-16 characters: letters, digits, _ or - (no spaces).",
                    "Invalid name", JOptionPane.WARNING_MESSAGE);
            return;
        }
        result = new ConnectInfo(host, port, name);
        dispose();
    }

    /** Shows the dialog and returns the entered values, or null if cancelled. */
    public ConnectInfo showDialog() {
        setVisible(true);
        return result;
    }
}
