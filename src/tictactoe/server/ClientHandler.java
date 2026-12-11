package tictactoe.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import tictactoe.common.Mark;
import tictactoe.common.Message;
import tictactoe.common.Protocol;

/**
 * Serves one connected client on its own thread.
 *
 * <p>Reads one line at a time, parses it into a {@link Message} and dispatches it.
 * The socket has a read timeout of {@link Protocol#PEER_TIMEOUT_MS}: because a
 * healthy client sends a PING every {@link Protocol#HEARTBEAT_INTERVAL_MS},
 * a timeout means the client is down (crashed, frozen or network lost).</p>
 */
class ClientHandler implements Runnable {

    private final TicTacToeServer server;
    private final Socket socket;
    private final int id;
    private final Object sendLock = new Object();

    private PrintWriter out;
    private volatile String name;
    private volatile GameSession session;
    private volatile Mark mark = Mark.EMPTY;
    private volatile boolean connected = true;

    ClientHandler(TicTacToeServer server, Socket socket, int id) {
        this.server = server;
        this.socket = socket;
        this.id = id;
    }

    @Override
    public void run() {
        Thread.currentThread().setName("client-" + id);
        String reason = "disconnected";
        try {
            socket.setSoTimeout(Protocol.PEER_TIMEOUT_MS);
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            synchronized (sendLock) {
                out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            }
            String line;
            while (connected && (line = in.readLine()) != null) {
                Message msg = Message.parse(line, false);
                if (msg != null && !handle(msg)) {
                    reason = "quit";
                    break;
                }
            }
        } catch (SocketTimeoutException e) {
            reason = "timed out (no heartbeat for " + Protocol.PEER_TIMEOUT_MS + " ms)";
        } catch (IOException e) {
            reason = connected ? "connection error: " + e.getMessage() : "closed";
        } catch (RuntimeException e) {
            // never let one bad client kill the server thread silently
            reason = "internal error: " + e;
            ServerLog.error("Handler #" + id + " crashed", e);
        } finally {
            cleanup(reason);
        }
    }

    /**
     * Handles one message.
     *
     * @return false when the connection should be closed
     */
    private boolean handle(Message msg) {
        String cmd = msg.command();

        if (Protocol.PING.equals(cmd)) {
            send(Protocol.PONG);
            return true;
        }
        if (Protocol.PONG.equals(cmd)) {
            return true; // receiving it already reset the read timeout
        }
        if (Protocol.QUIT.equals(cmd)) {
            return false;
        }

        if (name == null) {
            if (Protocol.HELLO.equals(cmd)) {
                handleHello(msg);
            } else {
                send(Message.of(Protocol.ERROR, "Send HELLO <name> first"));
            }
            return true;
        }

        switch (cmd) {
            case Protocol.HELLO:
                send(Message.of(Protocol.ERROR, "Already logged in as " + name));
                break;
            case Protocol.MOVE:
                handleMove(msg);
                break;
            case Protocol.CHAT:
                handleChat(msg);
                break;
            case Protocol.PLAY_AGAIN:
                handlePlayAgain();
                break;
            default:
                send(Message.of(Protocol.ERROR, "Unknown command " + cmd));
        }
        return true;
    }

    private void handleHello(Message msg) {
        String wanted = msg.arg(0);
        if (!Protocol.isValidName(wanted)) {
            send(Message.of(Protocol.ERROR, "Invalid name: use 1-16 letters, digits, _ or -"));
            return;
        }
        name = server.reserveName(wanted);
        send(Message.of(Protocol.WELCOME, name));
        ServerLog.info(name + " logged in (#" + id + ")");
        joinLobby();
    }

    private void handleMove(Message msg) {
        GameSession s = session;
        if (s == null) {
            send(Message.of(Protocol.INVALID, "You are not in a game"));
            return;
        }
        int cell = msg.intArg(0, -1);
        s.move(this, cell);
    }

    private void handleChat(Message msg) {
        String text = Protocol.sanitizeChat(msg.arg(0));
        if (text.isEmpty()) {
            return;
        }
        GameSession s = session;
        if (s == null) {
            send(Message.of(Protocol.INFO, "Chat is available once an opponent joins"));
            return;
        }
        s.chat(this, text);
    }

    private void handlePlayAgain() {
        GameSession s = session;
        if (s == null) {
            joinLobby();
        } else {
            s.requestRematch(this);
        }
    }

    /** Enters matchmaking; starts a game if an opponent was already waiting. */
    void joinLobby() {
        if (server.getLobby().isWaiting(this)) {
            send(Protocol.WAITING);
            return;
        }
        GameSession newSession = server.getLobby().join(this);
        if (newSession == null) {
            send(Protocol.WAITING);
            ServerLog.info(name + " is waiting for an opponent");
        } else {
            server.gameStarted();
            newSession.setOnFinished(server::gameFinished);
            newSession.start();
        }
    }

    /** Sends one line to this client. Thread-safe; failures mark the client as down. */
    void send(Object message) {
        synchronized (sendLock) {
            if (out == null || !connected) {
                return;
            }
            out.println(message.toString());
            if (out.checkError()) {
                connected = false;
                ServerLog.info("Send to " + displayName() + " failed, client is down");
            }
        }
    }

    /** Closes the socket; the reading thread then ends and runs cleanup. */
    void close() {
        connected = false;
        try {
            socket.close();
        } catch (IOException ignored) {
            // already closed
        }
    }

    private void cleanup(String reason) {
        connected = false;
        ServerLog.info(displayName() + " " + reason);
        GameSession s = session;
        if (s != null) {
            s.playerLeft(this);
        }
        server.removeClient(this);
        close();
    }

    private String displayName() {
        return name == null ? "Client #" + id : name;
    }

    // ---- accessors used by GameSession / Lobby ----

    int getId() {
        return id;
    }

    String getName() {
        return name;
    }

    GameSession getSession() {
        return session;
    }

    void setSession(GameSession session) {
        this.session = session;
    }

    Mark getMark() {
        return mark;
    }

    void setMark(Mark mark) {
        this.mark = mark;
    }

    boolean isConnected() {
        return connected;
    }
}
