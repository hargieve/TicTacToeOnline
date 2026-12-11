package tictactoe.client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

import tictactoe.common.Protocol;

/** In-game chat: a message log plus an input line. */
public class ChatPanel extends JPanel {

    private final JTextPane log = new JTextPane();
    private final JTextField input = new JTextField();
    private final JButton sendButton = new JButton("Send");
    private Consumer<String> onSend = s -> { };

    public ChatPanel() {
        super(new BorderLayout(6, 6));
        setBorder(BorderFactory.createTitledBorder("Chat"));
        setPreferredSize(new Dimension(260, 360));

        log.setEditable(false);
        log.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        add(new JScrollPane(log), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(4, 0));
        bottom.add(input, BorderLayout.CENTER);
        bottom.add(sendButton, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        input.addActionListener(e -> send());
        sendButton.addActionListener(e -> send());
        input.setToolTipText("Max. " + Protocol.MAX_CHAT_LENGTH + " characters, Enter to send");
    }

    public void setOnSend(Consumer<String> onSend) {
        this.onSend = onSend;
    }

    private void send() {
        String text = input.getText().trim();
        if (!text.isEmpty()) {
            onSend.accept(text);
            input.setText("");
        }
    }

    public void setInputEnabled(boolean enabled) {
        input.setEnabled(enabled);
        sendButton.setEnabled(enabled);
    }

    /** Appends "name: text"; our own lines and system lines get different colours. */
    public void addMessage(String from, String text, boolean mine) {
        append(from + ": ", mine ? BoardPanel.X_COLOR : BoardPanel.O_COLOR, true);
        append(text + "\n", Color.DARK_GRAY, false);
    }

    public void addSystem(String text) {
        append("• " + text + "\n", Color.GRAY, false);
    }

    private void append(String s, Color color, boolean bold) {
        StyledDocument doc = log.getStyledDocument();
        SimpleAttributeSet attr = new SimpleAttributeSet();
        StyleConstants.setForeground(attr, color);
        StyleConstants.setBold(attr, bold);
        try {
            doc.insertString(doc.getLength(), s, attr);
        } catch (BadLocationException ignored) {
            // cannot happen when appending at the end
        }
        log.setCaretPosition(doc.getLength());
    }

    /** Full chat text (for tests). */
    public String getLogText() {
        return log.getText();
    }
}
