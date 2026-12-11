package tictactoe.client;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import tictactoe.common.Protocol;

/**
 * Starts the Swing client.
 *
 * <pre>
 * java -cp client.jar tictactoe.client.ClientMain                 (shows the connect dialog)
 * java -cp client.jar tictactoe.client.ClientMain host port name  (connects directly)
 * </pre>
 */
public final class ClientMain {

    private ClientMain() { }

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = Protocol.DEFAULT_PORT;
        if (args.length > 1) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                System.err.println("Invalid port '" + args[1] + "', using " + port);
            }
        }
        String name = args.length > 2 ? args[2] : null;
        final int finalPort = port;

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // default look and feel is fine
            }
            GameFrame frame = new GameFrame(host, finalPort, name);
            frame.setVisible(true);
            if (name != null && Protocol.isValidName(name)) {
                frame.connect(host, finalPort, name);
            } else {
                frame.askAndConnect();
            }
        });
    }
}
