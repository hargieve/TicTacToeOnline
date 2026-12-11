package tictactoe.test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import tictactoe.common.Message;
import tictactoe.common.Protocol;

/**
 * STUB used to test the SERVER without the GUI: a raw socket client whose
 * every received line goes into a queue that the test inspects.
 * It can send any line (also illegal ones) and can be "crashed"
 * (socket closed without QUIT) or "frozen" (stops sending heartbeats).
 */
public class StubClient implements AutoCloseable {

    /** Marker put in the queue when the server closes the connection. */
    public static final Message EOF = Message.of("<EOF>");

    private final Socket socket;
    private final PrintWriter out;
    private final BlockingQueue<Message> inbox = new LinkedBlockingQueue<>();
    private volatile boolean heartbeat;
    private Thread heartbeatThread;

    public StubClient(String host, int port) throws IOException {
        socket = new Socket(host, port);
        socket.setTcpNoDelay(true);
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        Thread reader = new Thread(() -> {
            try {
                String line;
                while ((line = in.readLine()) != null) {
                    Message m = Message.parse(line, true);
                    if (m != null && !m.is(Protocol.PONG)) {
                        inbox.add(m);
                    }
                }
            } catch (IOException ignored) {
                // closed
            }
            inbox.add(EOF);
        }, "stub-reader");
        reader.setDaemon(true);
        reader.start();
    }

    /** Starts sending PING like a real client does. */
    public StubClient withHeartbeat() {
        heartbeat = true;
        heartbeatThread = new Thread(() -> {
            while (heartbeat) {
                send(Protocol.PING);
                try {
                    Thread.sleep(Protocol.HEARTBEAT_INTERVAL_MS);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "stub-heartbeat");
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
        return this;
    }

    /** Stops the heartbeat to simulate a frozen client. */
    public void freeze() {
        heartbeat = false;
        if (heartbeatThread != null) {
            heartbeatThread.interrupt();
        }
    }

    public synchronized void send(String line) {
        out.println(line);
    }

    /** Logs in and checks the WELCOME; returns the name the server assigned. */
    public String login(String name) throws InterruptedException {
        send(Protocol.HELLO + " " + name);
        Message m = expect(Protocol.WELCOME, 3000);
        return m.arg(0);
    }

    /** Next message (any command), or null on timeout. */
    public Message next(long timeoutMs) throws InterruptedException {
        return inbox.poll(timeoutMs, TimeUnit.MILLISECONDS);
    }

    /**
     * Waits for a message with the given command, skipping others.
     *
     * @throws AssertionError if it does not arrive in time
     */
    public Message expect(String command, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        StringBuilder skipped = new StringBuilder();
        while (true) {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) {
                throw new AssertionError("Did not receive " + command + " within " + timeoutMs
                        + " ms; skipped: [" + skipped + "]");
            }
            Message m = inbox.poll(left, TimeUnit.MILLISECONDS);
            if (m == null) {
                continue;
            }
            if (m.is(command)) {
                return m;
            }
            skipped.append(m).append("; ");
        }
    }

    /** Drops everything received so far. */
    public void clear() {
        inbox.clear();
    }

    /** Simulates a crash: closes the socket without saying QUIT. */
    public void crash() {
        freeze();
        try {
            socket.close();
        } catch (IOException ignored) {
            // closed
        }
    }

    @Override
    public void close() {
        freeze();
        try {
            if (!socket.isClosed()) {
                send(Protocol.QUIT);
            }
            socket.close();
        } catch (IOException ignored) {
            // closed
        }
    }
}
