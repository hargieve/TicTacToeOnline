package tictactoe.client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

import tictactoe.common.Mark;
import tictactoe.common.Protocol;

/**
 * The main client window. Implements {@link ServerListener}: every callback
 * arrives on the network thread and is moved to the Swing event thread with
 * {@link SwingUtilities#invokeLater}.
 */
public class GameFrame extends JFrame implements ServerListener {

    private final BoardPanel boardPanel = new BoardPanel();
    private final ChatPanel chatPanel = new ChatPanel();
    private final JLabel playersLabel = new JLabel("Not connected", JLabel.CENTER);
    private final JLabel scoreLabel = new JLabel(" ", JLabel.CENTER);
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton playAgainButton = new JButton("Play again");
    private final JButton reconnectButton = new JButton("Connect...");

    private ServerConnection connection;
    private String host;
    private int port;
    private String requestedName;
    private String myName;
    private String opponentName;
    private Mark myMark = Mark.EMPTY;
    private volatile boolean userDisconnect;

    public GameFrame(String host, int port, String name) {
        super("Tic-Tac-Toe Online");
        this.host = host;
        this.port = port;
        this.requestedName = name;
        buildUi();
    }

    private void buildUi() {
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                disconnect();
                dispose();
                System.exit(0);
            }
        });

        playersLabel.setFont(playersLabel.getFont().deriveFont(Font.BOLD, 16f));
        scoreLabel.setFont(scoreLabel.getFont().deriveFont(Font.PLAIN, 13f));
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 8));
        header.add(playersLabel, BorderLayout.CENTER);
        header.add(scoreLabel, BorderLayout.SOUTH);

        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.BOLD, 14f));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.add(playAgainButton);
        buttons.add(reconnectButton);
        JPanel footer = new JPanel(new BorderLayout());
        footer.setBorder(BorderFactory.createEmptyBorder(6, 10, 8, 8));
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(buttons, BorderLayout.EAST);

        JPanel center = new JPanel(new BorderLayout(8, 0));
        center.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        center.add(boardPanel, BorderLayout.CENTER);
        center.add(chatPanel, BorderLayout.EAST);

        getContentPane().add(header, BorderLayout.NORTH);
        getContentPane().add(center, BorderLayout.CENTER);
        getContentPane().add(footer, BorderLayout.SOUTH);

        boardPanel.setOnCellClicked(cell -> {
            boardPanel.setActive(false);           // avoid double clicks until the server answers
            if (connection != null) {
                setStatus("Sending move...", Color.DARK_GRAY);
                connection.sendMove(cell);
            }
        });
        chatPanel.setOnSend(text -> {
            if (connection != null) {
                connection.sendChat(text);
            }
        });
        playAgainButton.addActionListener(e -> {
            playAgainButton.setEnabled(false);
            if (connection != null) {
                connection.sendPlayAgain();
            }
        });
        reconnectButton.addActionListener(e -> askAndConnect());

        playAgainButton.setEnabled(false);
        chatPanel.setInputEnabled(false);
        pack();
        setMinimumSize(getSize());
        setLocationByPlatform(true);
    }

    /** Leaves the server politely (sends QUIT). Safe to call when not connected. */
    public void disconnect() {
        userDisconnect = true;
        if (connection != null) {
            connection.disconnect();
            connection = null;
        }
    }

    /** Shows the connect dialog, then connects. */
    public void askAndConnect() {
        ConnectDialog.ConnectInfo info = new ConnectDialog(this, host, port,
                requestedName == null ? "Player" : requestedName).showDialog();
        if (info != null) {
            connect(info.host, info.port, info.name);
        }
    }

    /** Connects in the background so the window never freezes. */
    public void connect(String host, int port, String name) {
        this.host = host;
        this.port = port;
        this.requestedName = name;
        this.userDisconnect = false;
        reconnectButton.setEnabled(false);
        setStatus("Connecting to " + host + ":" + port + "...", Color.DARK_GRAY);
        ServerConnection conn = new ServerConnection(this);

        new SwingWorker<Void, Void>() {
            private IOException error;

            @Override
            protected Void doInBackground() {
                try {
                    conn.connect(host, port, name);
                } catch (IOException e) {
                    error = e;
                }
                return null;
            }

            @Override
            protected void done() {
                if (error != null) {
                    reconnectButton.setEnabled(true);
                    reconnectButton.setText("Connect...");
                    setStatus("Not connected", Color.RED.darker());
                    JOptionPane.showMessageDialog(GameFrame.this,
                            error.getMessage() + "\n\nCheck that the server is started and that host/port are correct.",
                            "Cannot connect", JOptionPane.ERROR_MESSAGE);
                } else {
                    connection = conn;
                }
            }
        }.execute();
    }

    private void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color);
    }

    private void updatePlayers() {
        if (opponentName == null) {
            playersLabel.setText(myName == null ? "Not connected" : "You: " + myName);
        } else {
            playersLabel.setText("You: " + myName + " (" + myMark.symbol() + ")   vs   "
                    + opponentName + " (" + myMark.opponent().symbol() + ")");
        }
    }

    // ===================== ServerListener (network thread) =====================

    @Override
    public void onWelcome(String name) {
        SwingUtilities.invokeLater(() -> {
            myName = name;
            setTitle("Tic-Tac-Toe Online - " + name);
            updatePlayers();
            chatPanel.addSystem("Connected as " + name);
        });
    }

    @Override
    public void onWaiting() {
        SwingUtilities.invokeLater(() -> {
            opponentName = null;
            updatePlayers();
            boardPanel.clear();
            boardPanel.setActive(false);
            playAgainButton.setText("Play again");
            playAgainButton.setEnabled(false);
            chatPanel.setInputEnabled(false);
            setStatus("Waiting for an opponent...", Color.DARK_GRAY);
        });
    }

    @Override
    public void onGameStart(Mark mark, String opponent) {
        SwingUtilities.invokeLater(() -> {
            myMark = mark;
            opponentName = opponent;
            updatePlayers();
            boardPanel.clear();
            playAgainButton.setEnabled(false);
            chatPanel.setInputEnabled(true);
            chatPanel.addSystem("New game against " + opponent + ". You play " + mark.symbol() + ".");
        });
    }

    @Override
    public void onTurn(boolean myTurn) {
        SwingUtilities.invokeLater(() -> {
            boardPanel.setActive(myTurn);
            if (myTurn) {
                setStatus("Your turn - click a cell", new Color(0x2E7D32));
            } else {
                setStatus(opponentName + " is thinking...", Color.DARK_GRAY);
            }
        });
    }

    @Override
    public void onMoved(Mark mark, int cell) {
        SwingUtilities.invokeLater(() -> boardPanel.setCell(cell, mark));
    }

    @Override
    public void onInvalid(String reason) {
        SwingUtilities.invokeLater(() -> {
            setStatus("Not allowed: " + reason, Color.RED.darker());
            chatPanel.addSystem("Server: " + reason);
        });
    }

    @Override
    public void onGameOver(String result, int[] line) {
        SwingUtilities.invokeLater(() -> {
            boardPanel.setActive(false);
            boardPanel.setWinningLine(line);
            playAgainButton.setEnabled(true);
            switch (result) {
                case Protocol.RESULT_WIN:
                    setStatus("You win!", new Color(0x2E7D32));
                    break;
                case Protocol.RESULT_LOSE:
                    setStatus("You lose. " + opponentName + " wins.", Color.RED.darker());
                    break;
                default:
                    setStatus("Draw!", Color.DARK_GRAY);
            }
        });
    }

    @Override
    public void onScore(int myWins, int opponentWins, int draws) {
        SwingUtilities.invokeLater(() ->
                scoreLabel.setText("Score  -  you " + myWins + " : " + opponentWins + " opponent   (draws " + draws + ")"));
    }

    @Override
    public void onChat(String from, String text) {
        SwingUtilities.invokeLater(() -> chatPanel.addMessage(from, text, from.equals(myName)));
    }

    @Override
    public void onInfo(String text) {
        SwingUtilities.invokeLater(() -> chatPanel.addSystem(text));
    }

    @Override
    public void onOpponentLeft() {
        SwingUtilities.invokeLater(() -> {
            chatPanel.addSystem((opponentName == null ? "Your opponent" : opponentName) + " left the game.");
            opponentName = null;
            updatePlayers();
            boardPanel.setActive(false);
            chatPanel.setInputEnabled(false);
            playAgainButton.setText("Find new opponent");
            playAgainButton.setEnabled(true);
            setStatus("Your opponent disconnected.", new Color(0xE65100));
        });
    }

    @Override
    public void onError(String text) {
        SwingUtilities.invokeLater(() -> chatPanel.addSystem("Error: " + text));
    }

    @Override
    public void onDisconnected(String reason, boolean serverShutdown) {
        SwingUtilities.invokeLater(() -> {
            boardPanel.setActive(false);
            playAgainButton.setEnabled(false);
            chatPanel.setInputEnabled(false);
            reconnectButton.setText("Reconnect...");
            reconnectButton.setEnabled(true);
            opponentName = null;
            updatePlayers();
            setStatus("Disconnected: " + reason, Color.RED.darker());
            chatPanel.addSystem(reason);
            if (!userDisconnect && isDisplayable() && isVisible()) {
                JOptionPane.showMessageDialog(this,
                        reason + (serverShutdown ? "." : ".\nThe server may be down. Press Reconnect when it is back."),
                        serverShutdown ? "Server shut down" : "Connection lost",
                        JOptionPane.WARNING_MESSAGE);
            }
        });
    }

    // ---- for tests ----
    BoardPanel getBoardPanel() {
        return boardPanel;
    }

    String getStatusText() {
        return statusLabel.getText();
    }
}
