package tictactoe.test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * STUB used to test the CLIENT's network layer without the real server.
 * Accepts one connection; the test decides exactly what the "server" says,
 * and can make it crash (close) or freeze (stay silent).
 */
public class StubServer implements AutoCloseable {

    private final ServerSocket serverSocket;
    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
    private volatile Socket client;
    private volatile PrintWriter out;
    private volatile boolean autoPong = true;

    public StubServer() throws IOException {
        serverSocket = new ServerSocket(0);
        Thread t = new Thread(this::acceptOne, "stub-server");
        t.setDaemon(true);
        t.start();
    }

    private void acceptOne() {
        try {
            client = serverSocket.accept();
            out = new PrintWriter(new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = in.readLine()) != null) {
                received.add(line);
                if (autoPong && line.equals("PING")) {
                    out.println("PONG");
                }
            }
        } catch (IOException ignored) {
            // closed
        }
    }

    public int getPort() {
        return serverSocket.getLocalPort();
    }

    /** When false the stub never answers heartbeats (frozen server). */
    public void setAutoPong(boolean on) {
        autoPong = on;
    }

    /** Waits until the client is connected and sends a line. */
    public void send(String line) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        while (out == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        out.println(line);
    }

    /** Waits for a line from the client starting with the prefix (others are skipped). */
    public String expect(String prefix, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            String line = received.poll(deadline - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
            if (line != null && line.startsWith(prefix)) {
                return line;
            }
        }
        throw new AssertionError("Client did not send '" + prefix + "' within " + timeoutMs + " ms");
    }

    /** Simulates a server crash: the connection is cut without SHUTDOWN. */
    public void crash() {
        close();
    }

    @Override
    public void close() {
        try {
            if (client != null) {
                client.close();
            }
            serverSocket.close();
        } catch (IOException ignored) {
            // closed
        }
    }
}
