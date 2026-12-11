package tictactoe.client;

import tictactoe.common.Mark;

/**
 * The interface between the network layer ({@link ServerConnection}) and
 * whatever shows the game (the Swing {@link GameFrame}, or a test stub).
 *
 * <p>Every method corresponds to one server message of the protocol.
 * Methods are called on the connection's reader thread, NOT on the Swing
 * event thread; GUI implementations must hand the work over with
 * {@code SwingUtilities.invokeLater}.</p>
 */
public interface ServerListener {

    /** Login accepted; {@code name} is the (possibly adjusted) unique name. */
    void onWelcome(String name);

    /** Waiting in the lobby for an opponent. */
    void onWaiting();

    /** A new round starts; the board must be cleared. */
    void onGameStart(Mark myMark, String opponentName);

    /** Whose turn it is now. */
    void onTurn(boolean myTurn);

    /** A move was accepted by the server (either player's). */
    void onMoved(Mark mark, int cell);

    /** The server rejected our last request. */
    void onInvalid(String reason);

    /**
     * The round ended.
     *
     * @param result       Protocol.RESULT_WIN, RESULT_LOSE or RESULT_DRAW
     * @param winningLine  the three winning cells, or null for a draw
     */
    void onGameOver(String result, int[] winningLine);

    /** Running score of this pairing. */
    void onScore(int myWins, int opponentWins, int draws);

    void onChat(String from, String text);

    /** A neutral notice from the server (rematch requests etc.). */
    void onInfo(String text);

    /** The opponent disconnected (quit, crashed or timed out). */
    void onOpponentLeft();

    void onError(String text);

    /**
     * The connection to the server is gone. Called exactly once per connection.
     *
     * @param reason          human-readable explanation
     * @param serverShutdown  true if the server announced a planned SHUTDOWN,
     *                        false if the connection broke unexpectedly
     */
    void onDisconnected(String reason, boolean serverShutdown);
}
