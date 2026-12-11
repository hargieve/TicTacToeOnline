package tictactoe.server;

import tictactoe.common.Board;
import tictactoe.common.Mark;
import tictactoe.common.Message;
import tictactoe.common.Protocol;

/**
 * One match between two players. The server's Board here is the single
 * source of truth: clients only send MOVE requests, and the session decides
 * whether they are legal.
 *
 * <p>All public methods are synchronized: the two players' handler threads
 * call into the same session concurrently.</p>
 */
class GameSession {

    private final ClientHandler playerX;
    private final ClientHandler playerO;
    private final Board board = new Board();

    private Mark turn = Mark.X;
    private Mark starter = Mark.X;   // who starts this round (alternates)
    private boolean roundOver;
    private boolean closed;
    private boolean rematchX;
    private boolean rematchO;
    private int winsX;
    private int winsO;
    private int draws;
    private Runnable onFinished = () -> { };

    GameSession(ClientHandler first, ClientHandler second) {
        this.playerX = first;
        this.playerO = second;
        first.setMark(Mark.X);
        second.setMark(Mark.O);
        first.setSession(this);
        second.setSession(this);
    }

    void setOnFinished(Runnable r) {
        this.onFinished = r;
    }

    /** Sends START to both players and announces whose turn it is. */
    synchronized void start() {
        if (closed) {
            return;
        }
        ServerLog.info("Game started: " + playerX.getName() + " (X) vs " + playerO.getName() + " (O)");
        startRound();
    }

    private void startRound() {
        board.reset();
        roundOver = false;
        rematchX = false;
        rematchO = false;
        turn = starter;
        playerX.send(Message.of(Protocol.START, Mark.X.symbol(), playerO.getName()));
        playerO.send(Message.of(Protocol.START, Mark.O.symbol(), playerX.getName()));
        sendScores();
        announceTurn();
    }

    /** Handles a MOVE request from one of the players. */
    synchronized void move(ClientHandler player, int cell) {
        if (closed) {
            player.send(Message.of(Protocol.INVALID, "Your opponent has left"));
            return;
        }
        if (roundOver) {
            player.send(Message.of(Protocol.INVALID, "The game is over"));
            return;
        }
        if (player.getMark() != turn) {
            player.send(Message.of(Protocol.INVALID, "Not your turn"));
            return;
        }
        if (!board.isLegal(cell)) {
            player.send(Message.of(Protocol.INVALID, "Cell not available"));
            return;
        }

        board.place(cell, turn);
        Message moved = Message.of(Protocol.MOVED, turn.symbol(), cell);
        broadcast(moved);

        Mark winner = board.winner();
        if (winner != Mark.EMPTY) {
            roundOver = true;
            String line = lineToString(board.winningLine());
            ClientHandler w = winner == Mark.X ? playerX : playerO;
            ClientHandler l = other(w);
            if (winner == Mark.X) {
                winsX++;
            } else {
                winsO++;
            }
            w.send(Message.of(Protocol.GAME_OVER, Protocol.RESULT_WIN, line));
            l.send(Message.of(Protocol.GAME_OVER, Protocol.RESULT_LOSE, line));
            ServerLog.info("Game over: " + w.getName() + " beat " + l.getName());
            endRound();
        } else if (board.isFull()) {
            roundOver = true;
            draws++;
            broadcast(Message.of(Protocol.GAME_OVER, Protocol.RESULT_DRAW));
            ServerLog.info("Game over: draw between " + playerX.getName() + " and " + playerO.getName());
            endRound();
        } else {
            turn = turn.opponent();
            announceTurn();
        }
    }

    private void endRound() {
        sendScores();
        starter = starter.opponent();
        onFinished.run();
    }

    /** Relays a chat line to both players (the sender sees it echoed). */
    synchronized void chat(ClientHandler from, String text) {
        if (closed) {
            from.send(Message.of(Protocol.INFO, "Your opponent has left"));
            return;
        }
        broadcast(Message.of(Protocol.CHAT, from.getName(), text));
    }

    /** A player asks for another round. The round restarts when both asked. */
    synchronized void requestRematch(ClientHandler player) {
        if (closed) {
            return;
        }
        if (!roundOver) {
            player.send(Message.of(Protocol.INVALID, "The game is still running"));
            return;
        }
        if (player == playerX) {
            rematchX = true;
        } else {
            rematchO = true;
        }
        if (rematchX && rematchO) {
            ServerLog.info("Rematch: " + playerX.getName() + " vs " + playerO.getName());
            startRound();
        } else {
            player.send(Message.of(Protocol.INFO, "Waiting for " + other(player).getName() + " to accept the rematch"));
            other(player).send(Message.of(Protocol.INFO, player.getName() + " wants a rematch - press Play again"));
        }
    }

    /**
     * Called when a player's connection ends (quit, crash or timeout).
     * The opponent is told OPPONENT_LEFT and leaves the session; they can
     * send PLAY_AGAIN to look for a new opponent.
     */
    synchronized void playerLeft(ClientHandler player) {
        if (closed) {
            return;
        }
        closed = true;
        if (!roundOver) {
            onFinished.run(); // count abandoned games as finished
        }
        ClientHandler opponent = other(player);
        opponent.setSession(null);
        opponent.send(Protocol.OPPONENT_LEFT);
        player.setSession(null);
        ServerLog.info(player.getName() + " left the game against " + opponent.getName());
    }

    private void announceTurn() {
        ClientHandler current = turn == Mark.X ? playerX : playerO;
        current.send(Protocol.YOUR_TURN);
        other(current).send(Protocol.OPPONENT_TURN);
    }

    private void sendScores() {
        playerX.send(Message.of(Protocol.SCORE, winsX, winsO, draws));
        playerO.send(Message.of(Protocol.SCORE, winsO, winsX, draws));
    }

    private void broadcast(Message m) {
        playerX.send(m);
        playerO.send(m);
    }

    private ClientHandler other(ClientHandler p) {
        return p == playerX ? playerO : playerX;
    }

    private static String lineToString(int[] line) {
        return line[0] + "," + line[1] + "," + line[2];
    }

    // ---- for tests / logging ----

    synchronized String boardString() {
        return board.toString();
    }

    synchronized boolean isClosed() {
        return closed;
    }
}
