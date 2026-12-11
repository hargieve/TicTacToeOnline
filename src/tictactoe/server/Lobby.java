package tictactoe.server;

/**
 * Matchmaking: the first player waits, the second one is paired with them.
 * All methods are synchronized because many handler threads call them at once.
 */
class Lobby {

    private ClientHandler waiting;

    /**
     * Puts a player into matchmaking.
     *
     * @return the new GameSession when a pair was formed, otherwise null (player waits)
     */
    synchronized GameSession join(ClientHandler player) {
        if (waiting == null || waiting == player || !waiting.isConnected()) {
            waiting = player;
            return null;
        }
        ClientHandler first = waiting;
        waiting = null;
        return new GameSession(first, player);
    }

    /** Removes a player who disconnected while waiting. */
    synchronized void remove(ClientHandler player) {
        if (waiting == player) {
            waiting = null;
        }
    }

    synchronized boolean isWaiting(ClientHandler player) {
        return waiting == player;
    }
}
