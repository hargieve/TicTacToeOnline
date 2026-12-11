package tictactoe.common;

/**
 * The text-based communication protocol shared by the client and the server.
 *
 * <p>Every message is a single line of UTF-8 text terminated by '\n'.
 * A line starts with a COMMAND word in upper case, followed by zero or more
 * arguments separated by one space. For CHAT the last argument is free text
 * and may contain spaces.</p>
 *
 * <pre>
 * Client -> Server                 Server -> Client
 * ----------------                 ----------------
 * HELLO &lt;name&gt;                     WELCOME &lt;name&gt;
 * MOVE &lt;cell 0..8&gt;                 WAITING
 * CHAT &lt;text&gt;                      START &lt;X|O&gt; &lt;opponentName&gt;
 * PLAY_AGAIN                       YOUR_TURN | OPPONENT_TURN
 * PING                             MOVED &lt;X|O&gt; &lt;cell&gt;
 * PONG                             INVALID &lt;reason&gt;
 * QUIT                             GAME_OVER &lt;WIN|LOSE|DRAW&gt; [a,b,c]
 *                                  SCORE &lt;myWins&gt; &lt;opponentWins&gt; &lt;draws&gt;
 *                                  CHAT &lt;from&gt; &lt;text&gt;
 *                                  INFO &lt;text&gt;
 *                                  OPPONENT_LEFT
 *                                  ERROR &lt;text&gt;
 *                                  SHUTDOWN
 *                                  PING | PONG
 * </pre>
 */
public final class Protocol {

    private Protocol() { }

    /** Default TCP port of the server. */
    public static final int DEFAULT_PORT = 5555;

    /** How often (ms) the client sends a PING heartbeat. */
    public static final int HEARTBEAT_INTERVAL_MS = 2000;

    /** If nothing at all is received for this long (ms) the peer is considered down. */
    public static final int PEER_TIMEOUT_MS = 8000;

    /** Maximum length of a chat message (characters). */
    public static final int MAX_CHAT_LENGTH = 200;

    /** Maximum length of a player name. */
    public static final int MAX_NAME_LENGTH = 16;

    // ---- client -> server ----
    public static final String HELLO = "HELLO";
    public static final String MOVE = "MOVE";
    public static final String PLAY_AGAIN = "PLAY_AGAIN";
    public static final String QUIT = "QUIT";

    // ---- server -> client ----
    public static final String WELCOME = "WELCOME";
    public static final String WAITING = "WAITING";
    public static final String START = "START";
    public static final String YOUR_TURN = "YOUR_TURN";
    public static final String OPPONENT_TURN = "OPPONENT_TURN";
    public static final String MOVED = "MOVED";
    public static final String INVALID = "INVALID";
    public static final String GAME_OVER = "GAME_OVER";
    public static final String SCORE = "SCORE";
    public static final String INFO = "INFO";
    public static final String OPPONENT_LEFT = "OPPONENT_LEFT";
    public static final String ERROR = "ERROR";
    public static final String SHUTDOWN = "SHUTDOWN";

    // ---- both directions ----
    public static final String CHAT = "CHAT";
    public static final String PING = "PING";
    public static final String PONG = "PONG";

    // ---- GAME_OVER results ----
    public static final String RESULT_WIN = "WIN";
    public static final String RESULT_LOSE = "LOSE";
    public static final String RESULT_DRAW = "DRAW";

    /**
     * Checks a player name: 1..16 characters, letters, digits, '_' or '-'.
     */
    public static boolean isValidName(String name) {
        return name != null
                && !name.isEmpty()
                && name.length() <= MAX_NAME_LENGTH
                && name.matches("[A-Za-z0-9_\\-]+");
    }

    /**
     * Removes line breaks and trims a chat text so that it can never break
     * the one-message-per-line framing of the protocol.
     */
    public static String sanitizeChat(String text) {
        if (text == null) {
            return "";
        }
        String clean = text.replace('\r', ' ').replace('\n', ' ').trim();
        if (clean.length() > MAX_CHAT_LENGTH) {
            clean = clean.substring(0, MAX_CHAT_LENGTH);
        }
        return clean;
    }
}
