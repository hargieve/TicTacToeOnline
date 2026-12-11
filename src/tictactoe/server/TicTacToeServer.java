package tictactoe.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import tictactoe.common.Protocol;

/**
 * The multithreaded Tic-tac-toe server.
 *
 * <p>One "acceptor" thread waits for new connections. Every connected client
 * gets its own {@link ClientHandler} running on a thread from a cached pool.
 * Players are paired by the {@link Lobby}; each pair plays in a
 * {@link GameSession}.</p>
 *
 * <p>Usage: {@code java -cp server.jar tictactoe.server.TicTacToeServer [port]}<br>
 * Console commands while running: {@code list}, {@code stats}, {@code stop}.</p>
 */
public class TicTacToeServer {

    private final int requestedPort;
    private final Lobby lobby = new Lobby();
    private final Set<ClientHandler> clients = ConcurrentHashMap.newKeySet();
    private final Set<String> names = ConcurrentHashMap.newKeySet();
    private final ExecutorService pool = Executors.newCachedThreadPool(new NamedThreadFactory("client"));
    private final AtomicInteger clientCounter = new AtomicInteger();
    private final AtomicInteger gamesStarted = new AtomicInteger();
    private final AtomicInteger gamesFinished = new AtomicInteger();

    private volatile ServerSocket serverSocket;
    private volatile boolean running;
    private Thread acceptThread;

    public TicTacToeServer(int port) {
        this.requestedPort = port;
    }

    /** Opens the server socket and starts accepting clients in a background thread. */
    public synchronized void start() throws IOException {
        if (running) {
            return;
        }
        serverSocket = new ServerSocket(requestedPort);
        running = true;
        acceptThread = new Thread(this::acceptLoop, "acceptor");
        acceptThread.start();
        ServerLog.info("Server started on port " + getPort());
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                ClientHandler handler = new ClientHandler(this, socket, clientCounter.incrementAndGet());
                clients.add(handler);
                ServerLog.info("Connection #" + handler.getId() + " from " + socket.getRemoteSocketAddress());
                pool.execute(handler);
            } catch (SocketException e) {
                if (running) {
                    ServerLog.error("Accept failed", e);
                }
            } catch (IOException e) {
                ServerLog.error("Accept failed", e);
            }
        }
    }

    /**
     * Stops the server gracefully: every client is told SHUTDOWN so it knows
     * the server is going down, then all sockets are closed.
     */
    public synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;
        ServerLog.info("Server shutting down, notifying " + clients.size() + " client(s)");
        for (ClientHandler c : new ArrayList<>(clients)) {
            c.send(Protocol.SHUTDOWN);
            c.close();
        }
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // closing anyway
        }
        pool.shutdownNow();
        ServerLog.info("Server stopped");
    }

    /**
     * Simulates a crash: closes every socket WITHOUT sending SHUTDOWN.
     * Used by tests to check that clients detect an unexpected server death.
     */
    public synchronized void crash() {
        running = false;
        for (ClientHandler c : new ArrayList<>(clients)) {
            c.close();
        }
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // closing anyway
        }
        pool.shutdownNow();
    }

    /** Reserves a unique player name: "Ann", then "Ann2", "Ann3", ... */
    String reserveName(String wanted) {
        String base = wanted.length() > Protocol.MAX_NAME_LENGTH - 2
                ? wanted.substring(0, Protocol.MAX_NAME_LENGTH - 2) : wanted;
        if (names.add(wanted)) {
            return wanted;
        }
        for (int i = 2; ; i++) {
            String candidate = base + i;
            if (names.add(candidate)) {
                return candidate;
            }
        }
    }

    /** Called by a handler when its connection has ended. */
    void removeClient(ClientHandler handler) {
        clients.remove(handler);
        if (handler.getName() != null) {
            names.remove(handler.getName());
        }
        lobby.remove(handler);
    }

    Lobby getLobby() {
        return lobby;
    }

    void gameStarted() {
        gamesStarted.incrementAndGet();
    }

    void gameFinished() {
        gamesFinished.incrementAndGet();
    }

    public int getPort() {
        ServerSocket s = serverSocket;
        return s == null ? requestedPort : s.getLocalPort();
    }

    public boolean isRunning() {
        return running;
    }

    public int getClientCount() {
        return clients.size();
    }

    public int getGamesStarted() {
        return gamesStarted.get();
    }

    public int getGamesFinished() {
        return gamesFinished.get();
    }

    /** Names of all logged-in players (for the console "list" command). */
    public List<String> getPlayerNames() {
        List<String> list = new ArrayList<>();
        for (ClientHandler c : clients) {
            if (c.getName() != null) {
                list.add(c.getName() + (c.getSession() == null ? " (lobby)" : " (playing)"));
            }
        }
        return list;
    }

    // ------------------------------------------------------------------

    public static void main(String[] args) throws IOException {
        int port = Protocol.DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("Invalid port '" + args[0] + "', using " + port);
            }
        }
        TicTacToeServer server = new TicTacToeServer(port);
        try {
            server.start();
        } catch (IOException e) {
            System.err.println("Could not start the server on port " + port + ": " + e.getMessage());
            System.err.println("Is another server already running? Try another port: run-server " + (port + 1));
            System.exit(1);
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "shutdown-hook"));
        System.out.println("Type 'list', 'stats' or 'stop'.");

        BufferedReader console = new BufferedReader(new InputStreamReader(System.in));
        String line;
        while (server.isRunning() && (line = console.readLine()) != null) {
            switch (line.trim().toLowerCase()) {
                case "list":
                    System.out.println("Players: " + server.getPlayerNames());
                    break;
                case "stats":
                    System.out.println("Clients: " + server.getClientCount()
                            + ", games started: " + server.getGamesStarted()
                            + ", games finished: " + server.getGamesFinished());
                    break;
                case "stop":
                case "quit":
                case "exit":
                    server.stop();
                    System.exit(0);
                    return;
                case "":
                    break;
                default:
                    System.out.println("Unknown command. Use: list, stats, stop");
            }
        }
    }
}
