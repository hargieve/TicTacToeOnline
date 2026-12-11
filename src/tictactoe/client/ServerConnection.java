package tictactoe.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import tictactoe.common.Mark;
import tictactoe.common.Message;
import tictactoe.common.Protocol;

/**
 * The client side of the network: one socket, one reader thread and one
 * heartbeat thread. Turns incoming lines into {@link ServerListener} calls,
 * and offers simple methods to send requests.
 *
 * <p>Server-down detection works three ways:</p>
 * <ol>
 *   <li>the server says SHUTDOWN (planned stop),</li>
 *   <li>the socket closes / errors (server process killed),</li>
 *   <li>no data at all for {@link Protocol#PEER_TIMEOUT_MS} although we PING
 *       every {@link Protocol#HEARTBEAT_INTERVAL_MS} (server frozen, cable pulled).</li>
 * </ol>
 */
public class ServerConnection {

    /** How long (ms) to wait for the TCP connection to be established. */
    public static final int CONNECT_TIMEOUT_MS = 5000;

    private final ServerListener listener;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final Object sendLock = new Object();

    private Socket socket;
    private PrintWriter out;
    private ScheduledExecutorService heartbeat;
    private volatile boolean serverShutdown;

    public ServerConnection(ServerListener listener) {
        this.listener = listener;
    }

    /**
     * Connects and logs in. Blocks until the TCP connection is up (or fails);
     * the server's answers then arrive asynchronously through the listener.
     *
     * @throws IOException with a user-friendly message when the server cannot be reached
     */
    public void connect(String host, int port, String name) throws IOException {
        socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        } catch (UnknownHostException e) {
            throw new IOException("Unknown host '" + host + "'", e);
        } catch (ConnectException e) {
            throw new IOException("No server is running at " + host + ":" + port, e);
        } catch (SocketTimeoutException e) {
            throw new IOException("The server at " + host + ":" + port + " did not answer", e);
        }
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(Protocol.PEER_TIMEOUT_MS);
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

        Thread reader = new Thread(() -> readLoop(in), "server-reader");
        reader.setDaemon(true);
        reader.start();

        heartbeat = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "heartbeat");
            t.setDaemon(true);
            return t;
        });
        heartbeat.scheduleAtFixedRate(() -> send(Protocol.PING),
                Protocol.HEARTBEAT_INTERVAL_MS, Protocol.HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS);

        send(Message.of(Protocol.HELLO, name));
    }

    private void readLoop(BufferedReader in) {
        String reason = "The server closed the connection";
        try {
            String line;
            while ((line = in.readLine()) != null) {
                Message m = Message.parse(line, true);
                if (m != null) {
                    dispatch(m);
                }
                if (serverShutdown) {
                    reason = "The server was shut down";
                    break;
                }
            }
        } catch (SocketTimeoutException e) {
            reason = "The server is not responding (no data for "
                    + Protocol.PEER_TIMEOUT_MS / 1000 + " s)";
        } catch (IOException e) {
            reason = closed.get() ? "Disconnected" : "Connection to the server was lost";
        } catch (RuntimeException e) {
            reason = "Client error: " + e;
        }
        finish(reason);
    }

    private void dispatch(Message m) {
        switch (m.command()) {
            case Protocol.WELCOME:
                listener.onWelcome(m.arg(0));
                break;
            case Protocol.WAITING:
                listener.onWaiting();
                break;
            case Protocol.START:
                listener.onGameStart(Mark.fromString(m.arg(0)), m.arg(1));
                break;
            case Protocol.YOUR_TURN:
                listener.onTurn(true);
                break;
            case Protocol.OPPONENT_TURN:
                listener.onTurn(false);
                break;
            case Protocol.MOVED:
                listener.onMoved(Mark.fromString(m.arg(0)), m.intArg(1, -1));
                break;
            case Protocol.INVALID:
                listener.onInvalid(m.arg(0));
                break;
            case Protocol.GAME_OVER:
                listener.onGameOver(m.arg(0), parseLine(m.arg(1)));
                break;
            case Protocol.SCORE:
                listener.onScore(m.intArg(0, 0), m.intArg(1, 0), m.intArg(2, 0));
                break;
            case Protocol.CHAT:
                listener.onChat(m.arg(0), m.arg(1));
                break;
            case Protocol.INFO:
                listener.onInfo(m.arg(0));
                break;
            case Protocol.OPPONENT_LEFT:
                listener.onOpponentLeft();
                break;
            case Protocol.ERROR:
                listener.onError(m.arg(0));
                break;
            case Protocol.SHUTDOWN:
                serverShutdown = true;
                break;
            case Protocol.PING:
                send(Protocol.PONG);
                break;
            case Protocol.PONG:
                break; // heartbeat answer; receiving it reset the read timeout
            default:
                // unknown messages are ignored so that newer servers stay compatible
                break;
        }
    }

    static int[] parseLine(String s) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        String[] parts = s.split(",");
        if (parts.length != 3) {
            return null;
        }
        try {
            return new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ---- requests ----

    public void sendMove(int cell) {
        send(Message.of(Protocol.MOVE, cell));
    }

    public void sendChat(String text) {
        String clean = Protocol.sanitizeChat(text);
        if (!clean.isEmpty()) {
            send(Protocol.CHAT + " " + clean);
        }
    }

    public void sendPlayAgain() {
        send(Protocol.PLAY_AGAIN);
    }

    /** Leaves politely (QUIT) and closes the connection. */
    public void disconnect() {
        if (closed.get()) {
            return;
        }
        send(Protocol.QUIT);
        finish("Disconnected");
    }

    public boolean isConnected() {
        return !closed.get();
    }

    private void send(Object message) {
        synchronized (sendLock) {
            if (out == null || closed.get()) {
                return;
            }
            out.println(message.toString());
            if (out.checkError()) {
                // the reader thread will normally report this; close to make sure
                closeQuietly();
            }
        }
    }

    /** Ends the connection and notifies the listener exactly once. */
    private void finish(String reason) {
        if (closed.compareAndSet(false, true)) {
            closeQuietly();
            listener.onDisconnected(reason, serverShutdown);
        }
    }

    private void closeQuietly() {
        if (heartbeat != null) {
            heartbeat.shutdownNow();
        }
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
            // nothing to do
        }
    }
}
