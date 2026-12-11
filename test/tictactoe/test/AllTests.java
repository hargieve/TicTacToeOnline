package tictactoe.test;

import static tictactoe.test.MiniTest.assertEquals;
import static tictactoe.test.MiniTest.assertFalse;
import static tictactoe.test.MiniTest.assertThrows;
import static tictactoe.test.MiniTest.assertTrue;
import static tictactoe.test.MiniTest.section;
import static tictactoe.test.MiniTest.test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import tictactoe.client.ServerConnection;
import tictactoe.common.Board;
import tictactoe.common.Mark;
import tictactoe.common.Message;
import tictactoe.common.Protocol;
import tictactoe.server.ServerLog;
import tictactoe.server.TicTacToeServer;

/**
 * Runs every test of the project:
 * <ol>
 *   <li>Unit tests of the game logic and the protocol (no network).</li>
 *   <li>Server tests, driven by {@link StubClient} (client stub).</li>
 *   <li>Client network tests, driven by {@link StubServer} (server stub).</li>
 *   <li>End-to-end test: real server + two real client connections.</li>
 *   <li>Failure tests: client down / server down / frozen peers.</li>
 *   <li>Multithreaded load test with many concurrent games.</li>
 * </ol>
 * Usage: {@code java -cp out:out-test tictactoe.test.AllTests [quick]}
 * ("quick" skips the slow timeout and large load tests).
 */
public final class AllTests {

    private static final long T = 3000; // default wait for a message (ms)

    private AllTests() { }

    public static void main(String[] args) throws Exception {
        boolean quick = args.length > 0 && args[0].equalsIgnoreCase("quick");
        ServerLog.setEnabled(false);
        long start = System.currentTimeMillis();

        boardTests();
        protocolTests();
        serverTests();
        clientTests();
        endToEndTest();
        failureTests(quick);
        loadTests(quick);

        System.out.println();
        System.out.println("==========================================================");
        System.out.printf("Passed: %d   Failed: %d   Time: %.1f s%n",
                MiniTest.passed(), MiniTest.failed(), (System.currentTimeMillis() - start) / 1000.0);
        for (String f : MiniTest.failures()) {
            System.out.println("  FAILED: " + f);
        }
        System.exit(MiniTest.failed() == 0 ? 0 : 1);
    }

    // =====================================================================
    // 1. Unit tests: Board
    // =====================================================================
    private static void boardTests() {
        section("Unit tests: Board (game logic)");

        test("new board is empty, not over", () -> {
            Board b = new Board();
            assertEquals("---------", b.toString());
            assertEquals(9, b.countEmpty());
            assertFalse(b.isGameOver(), "new board must not be over");
            assertEquals(Mark.EMPTY, b.winner());
        });

        test("place marks a cell; occupied cell is illegal", () -> {
            Board b = new Board();
            b.place(4, Mark.X);
            assertEquals(Mark.X, b.get(4));
            assertFalse(b.isLegal(4), "occupied cell must be illegal");
            assertThrows(IllegalArgumentException.class, () -> b.place(4, Mark.O));
        });

        test("out-of-range and EMPTY moves are rejected", () -> {
            Board b = new Board();
            assertFalse(b.isLegal(-1), "-1 illegal");
            assertFalse(b.isLegal(9), "9 illegal");
            assertThrows(IllegalArgumentException.class, () -> b.place(9, Mark.X));
            assertThrows(IllegalArgumentException.class, () -> b.place(0, Mark.EMPTY));
        });

        test("all 8 winning lines are detected for X and O", () -> {
            for (Mark m : new Mark[] {Mark.X, Mark.O}) {
                for (int[] line : Board.LINES) {
                    Board b = new Board();
                    for (int c : line) {
                        b.place(c, m);
                    }
                    assertEquals(m, b.winner());
                    assertTrue(java.util.Arrays.equals(line, b.winningLine()), "wrong line");
                    assertTrue(b.isGameOver(), "won board must be over");
                }
            }
        });

        test("full board without line is a draw", () -> {
            Board b = new Board();
            // X O X / X O O / O X X
            String s = "XOXXOOOXX";
            for (int i = 0; i < 9; i++) {
                b.place(i, Mark.fromString(String.valueOf(s.charAt(i))));
            }
            assertTrue(b.isFull(), "board full");
            assertEquals(Mark.EMPTY, b.winner());
            assertTrue(b.isGameOver(), "draw is game over");
        });

        test("reset empties the board", () -> {
            Board b = new Board();
            b.place(0, Mark.X);
            b.reset();
            assertEquals("---------", b.toString());
        });

        test("Mark.opponent and fromString", () -> {
            assertEquals(Mark.O, Mark.X.opponent());
            assertEquals(Mark.X, Mark.O.opponent());
            assertEquals(Mark.X, Mark.fromString("x"));
            assertEquals(Mark.EMPTY, Mark.fromString("?"));
        });
    }

    // =====================================================================
    // 1b. Unit tests: Protocol / Message
    // =====================================================================
    private static void protocolTests() {
        section("Unit tests: Protocol and Message");

        test("format and parse round trip", () -> {
            Message m = Message.of(Protocol.MOVED, "X", 4);
            assertEquals("MOVED X 4", m.toString());
            Message p = Message.parse("MOVED X 4", true);
            assertEquals(m, p);
            assertEquals(4, p.intArg(1, -1));
        });

        test("server CHAT keeps spaces in the text", () -> {
            Message p = Message.parse("CHAT Alice good game, well played!", true);
            assertEquals("Alice", p.arg(0));
            assertEquals("good game, well played!", p.arg(1));
        });

        test("client CHAT is one free-text argument", () -> {
            Message p = Message.parse("CHAT hello there", false);
            assertEquals(1, p.argCount());
            assertEquals("hello there", p.arg(0));
        });

        test("command is case-insensitive, empty line gives null", () -> {
            assertEquals(Protocol.MOVE, Message.parse("move 3", false).command());
            assertTrue(Message.parse("   ", false) == null, "blank -> null");
        });

        test("bad number argument falls back", () -> {
            assertEquals(-1, Message.parse("MOVE abc", false).intArg(0, -1));
            assertEquals(-1, Message.parse("MOVE", false).intArg(0, -1));
        });

        test("name validation", () -> {
            assertTrue(Protocol.isValidName("Umar_01"), "valid");
            assertFalse(Protocol.isValidName(""), "empty");
            assertFalse(Protocol.isValidName("two words"), "space");
            assertFalse(Protocol.isValidName("abcdefghijklmnopq"), "17 chars");
            assertFalse(Protocol.isValidName(null), "null");
        });

        test("chat sanitising removes newlines and limits length", () -> {
            assertEquals("a b", Protocol.sanitizeChat("a\nb"));
            String longText = "x".repeat(500);
            assertEquals(Protocol.MAX_CHAT_LENGTH, Protocol.sanitizeChat(longText).length());
        });
    }

    // =====================================================================
    // 2. Server tests with client stubs
    // =====================================================================
    private static TicTacToeServer newServer() throws IOException {
        TicTacToeServer s = new TicTacToeServer(0); // 0 = any free port
        s.start();
        return s;
    }

    private static StubClient stub(TicTacToeServer s) throws IOException {
        return new StubClient("localhost", s.getPort()).withHeartbeat();
    }

    /** Logs in two stubs and returns {X, O}. */
    private static StubClient[] pair(TicTacToeServer s, String a, String b) throws Exception {
        StubClient x = stub(s);
        x.login(a);
        x.expect(Protocol.WAITING, T);
        StubClient o = stub(s);
        o.login(b);
        assertEquals("START X " + b, x.expect(Protocol.START, T).toString());
        assertEquals("START O " + a, o.expect(Protocol.START, T).toString());
        x.expect(Protocol.YOUR_TURN, T);
        o.expect(Protocol.OPPONENT_TURN, T);
        return new StubClient[] {x, o};
    }

    private static void serverTests() {
        section("Server tests (using StubClient)");

        test("HELLO -> WELCOME, then WAITING", () -> {
            TicTacToeServer s = newServer();
            try (StubClient c = stub(s)) {
                assertEquals("Ann", c.login("Ann"));
                c.expect(Protocol.WAITING, T);
            } finally {
                s.stop();
            }
        });

        test("commands before HELLO are refused", () -> {
            TicTacToeServer s = newServer();
            try (StubClient c = stub(s)) {
                c.send("MOVE 4");
                assertTrue(c.expect(Protocol.ERROR, T).arg(0).contains("HELLO"), "should ask for HELLO");
            } finally {
                s.stop();
            }
        });

        test("invalid name is refused", () -> {
            TicTacToeServer s = newServer();
            try (StubClient c = stub(s)) {
                c.send("HELLO bad*name");
                c.expect(Protocol.ERROR, T);
            } finally {
                s.stop();
            }
        });

        test("duplicate names become unique (Ann, Ann2)", () -> {
            TicTacToeServer s = newServer();
            try (StubClient a = stub(s); StubClient b = stub(s)) {
                assertEquals("Ann", a.login("Ann"));
                assertEquals("Ann2", b.login("Ann"));
            } finally {
                s.stop();
            }
        });

        test("two players are paired: START X/O and turns", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            p[0].close();
            p[1].close();
            s.stop();
        });

        test("moving out of turn -> INVALID", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            p[1].send("MOVE 0");
            assertEquals("Not your turn", p[1].expect(Protocol.INVALID, T).arg(0));
            p[0].close();
            p[1].close();
            s.stop();
        });

        test("occupied / out-of-range / non-numeric cell -> INVALID", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            p[0].send("MOVE 4");
            p[1].expect(Protocol.YOUR_TURN, T);
            p[1].send("MOVE 4");
            p[1].expect(Protocol.INVALID, T);
            p[1].send("MOVE 9");
            p[1].expect(Protocol.INVALID, T);
            p[1].send("MOVE abc");
            p[1].expect(Protocol.INVALID, T);
            p[0].close();
            p[1].close();
            s.stop();
        });

        test("X wins on the top row: GAME_OVER WIN/LOSE + SCORE", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            StubClient x = p[0];
            StubClient o = p[1];
            play(x, o, new int[] {0, 3, 1, 4, 2});
            assertEquals("GAME_OVER WIN 0,1,2", x.expect(Protocol.GAME_OVER, T).toString());
            assertEquals("GAME_OVER LOSE 0,1,2", o.expect(Protocol.GAME_OVER, T).toString());
            assertEquals("SCORE 1 0 0", x.expect(Protocol.SCORE, T).toString());
            assertEquals("SCORE 0 1 0", o.expect(Protocol.SCORE, T).toString());
            x.send("MOVE 8");
            assertEquals("The game is over", x.expect(Protocol.INVALID, T).arg(0));
            x.close();
            o.close();
            s.stop();
        });

        test("full board without winner -> GAME_OVER DRAW", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            // X:0 O:1 X:2 O:4 X:3 O:5 X:7 O:6 X:8 -> XOX / XOO / OXX
            play(p[0], p[1], new int[] {0, 1, 2, 4, 3, 5, 7, 6, 8});
            assertEquals("GAME_OVER DRAW", p[0].expect(Protocol.GAME_OVER, T).toString());
            assertEquals("GAME_OVER DRAW", p[1].expect(Protocol.GAME_OVER, T).toString());
            assertEquals("SCORE 0 0 1", p[0].expect(Protocol.SCORE, T).toString());
            p[0].close();
            p[1].close();
            s.stop();
        });

        test("chat is relayed to both players with spaces intact", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            p[0].send("CHAT good luck, have fun!");
            assertEquals("good luck, have fun!", p[1].expect(Protocol.CHAT, T).arg(1));
            assertEquals("Alice", p[0].expect(Protocol.CHAT, T).arg(0));
            p[0].close();
            p[1].close();
            s.stop();
        });

        test("UTF-8 chat (accents, emoji) arrives unchanged", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            String text = "selamat main \u00e9\u00e8 \uD83D\uDE00";
            p[0].send("CHAT " + text);
            assertEquals(text, p[1].expect(Protocol.CHAT, T).arg(1));
            p[0].close();
            p[1].close();
            s.stop();
        });

        test("rematch: both PLAY_AGAIN -> new round, other player starts", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            play(p[0], p[1], new int[] {0, 3, 1, 4, 2});
            p[0].expect(Protocol.GAME_OVER, T);
            p[1].expect(Protocol.GAME_OVER, T);
            p[0].send(Protocol.PLAY_AGAIN);
            assertTrue(p[1].expect(Protocol.INFO, T).arg(0).contains("rematch"), "rematch info");
            p[1].send(Protocol.PLAY_AGAIN);
            p[0].expect(Protocol.START, T);
            p[1].expect(Protocol.START, T);
            p[1].expect(Protocol.YOUR_TURN, T);  // O starts round 2
            p[0].expect(Protocol.OPPONENT_TURN, T);
            p[0].close();
            p[1].close();
            s.stop();
        });

        test("PLAY_AGAIN while game is running -> INVALID", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            p[0].send(Protocol.PLAY_AGAIN);
            p[0].expect(Protocol.INVALID, T);
            p[0].close();
            p[1].close();
            s.stop();
        });

        test("PING is answered with PONG", () -> {
            TicTacToeServer s = newServer();
            // a stub that keeps PONG lines (StubClient filters them out)
            java.net.Socket sock = new java.net.Socket("localhost", s.getPort());
            java.io.PrintWriter w = new java.io.PrintWriter(sock.getOutputStream(), true);
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(sock.getInputStream()));
            w.println("PING");
            assertEquals("PONG", r.readLine());
            sock.close();
            s.stop();
        });
    }

    /** Plays the given cells alternately, starting with a[0]=X, waiting for each MOVED. */
    private static void play(StubClient x, StubClient o, int[] cells) throws InterruptedException {
        for (int i = 0; i < cells.length; i++) {
            StubClient mover = i % 2 == 0 ? x : o;
            mover.send("MOVE " + cells[i]);
            x.expect(Protocol.MOVED, T);
            o.expect(Protocol.MOVED, T);
        }
    }

    // =====================================================================
    // 3. Client network tests with a server stub
    // =====================================================================
    private static void clientTests() {
        section("Client network tests (using StubServer)");

        test("connecting to a port without server gives a clear error", () -> {
            int freePort;
            try (java.net.ServerSocket tmp = new java.net.ServerSocket(0)) {
                freePort = tmp.getLocalPort();
            }
            ServerConnection c = new ServerConnection(new RecordingListener());
            try {
                c.connect("localhost", freePort, "Ann");
                throw new AssertionError("connect should fail");
            } catch (IOException e) {
                assertTrue(e.getMessage().contains("No server is running"), e.getMessage());
            }
        });

        test("client sends HELLO and decodes every server message", () -> {
            try (StubServer srv = new StubServer()) {
                RecordingListener l = new RecordingListener();
                ServerConnection c = new ServerConnection(l);
                c.connect("localhost", srv.getPort(), "Ann");
                assertEquals("HELLO Ann", srv.expect("HELLO", T));
                srv.send("WELCOME Ann");
                l.expect("welcome Ann", T);
                srv.send("WAITING");
                l.expect("waiting", T);
                srv.send("START O Bob");
                l.expect("start O Bob", T);
                srv.send("OPPONENT_TURN");
                l.expect("turn false", T);
                srv.send("MOVED X 4");
                l.expect("moved X 4", T);
                srv.send("YOUR_TURN");
                l.expect("turn true", T);
                srv.send("CHAT Bob nice move, Ann!");
                l.expect("chat Bob|nice move, Ann!", T);
                srv.send("GAME_OVER LOSE 2,4,6");
                l.expect("gameover LOSE [2, 4, 6]", T);
                srv.send("GAME_OVER DRAW");
                l.expect("gameover DRAW null", T);
                srv.send("SCORE 1 2 3");
                l.expect("score 1 2 3", T);
                srv.send("OPPONENT_LEFT");
                l.expect("opponentleft", T);
                c.disconnect();
            }
        });

        test("client requests are formatted correctly", () -> {
            try (StubServer srv = new StubServer()) {
                ServerConnection c = new ServerConnection(new RecordingListener());
                c.connect("localhost", srv.getPort(), "Ann");
                c.sendMove(7);
                assertEquals("MOVE 7", srv.expect("MOVE", T));
                c.sendChat("line1\nline2");   // newline must not break framing
                assertEquals("CHAT line1 line2", srv.expect("CHAT", T));
                c.sendPlayAgain();
                srv.expect("PLAY_AGAIN", T);
                c.disconnect();
                srv.expect("QUIT", T);
            }
        });

        test("client sends heartbeat PINGs", () -> {
            try (StubServer srv = new StubServer()) {
                ServerConnection c = new ServerConnection(new RecordingListener());
                c.connect("localhost", srv.getPort(), "Ann");
                srv.expect("PING", Protocol.HEARTBEAT_INTERVAL_MS + 1500);
                c.disconnect();
            }
        });
    }

    // =====================================================================
    // 4. End-to-end: real server, two real ServerConnection clients
    // =====================================================================
    private static void endToEndTest() {
        section("End-to-end (real server + real client connections)");

        test("full game Alice vs Bob through ServerConnection", () -> {
            TicTacToeServer s = newServer();
            RecordingListener la = new RecordingListener();
            RecordingListener lb = new RecordingListener();
            ServerConnection a = new ServerConnection(la);
            ServerConnection b = new ServerConnection(lb);
            a.connect("localhost", s.getPort(), "Alice");
            la.expect("waiting", T);
            b.connect("localhost", s.getPort(), "Bob");
            la.expect("start X Bob", T);
            lb.expect("start O Alice", T);
            int[] moves = {4, 0, 2, 6, 3, 5, 1, 7, 8};
            // X:4 O:0 X:2 O:6 X:3 O:5 X:1 O:7 X:8 -> diag? check: X has 4,2,3,1,8
            // lines for X: {1,4,7}? 7 is O. {2,4,6}? 6 is O. {3,4,5}? 5 is O. {0,4,8}? 0 is O.
            // {2,5,8}? 5 is O. {1,4,7} no. {0,1,2}? 0 is O. -> draw
            for (int i = 0; i < moves.length; i++) {
                ServerConnection mover = i % 2 == 0 ? a : b;
                RecordingListener ml = i % 2 == 0 ? la : lb;
                ml.expect("turn true", T);
                mover.sendMove(moves[i]);
                la.expect("moved", T);
                lb.expect("moved", T);
            }
            la.expect("gameover DRAW", T);
            lb.expect("gameover DRAW", T);
            a.sendChat("gg");
            lb.expect("chat Alice|gg", T);
            a.disconnect();
            lb.expect("opponentleft", T);
            b.disconnect();
            s.stop();
        });
    }

    // =====================================================================
    // 5. Failure tests: client down, server down
    // =====================================================================
    private static void failureTests(boolean quick) {
        section("Failure handling (client down / server down)");

        test("client crashes mid-game -> opponent gets OPPONENT_LEFT", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            p[1].crash();
            p[0].expect(Protocol.OPPONENT_LEFT, T);
            waitFor(() -> s.getClientCount() == 1, T);
            assertEquals(1, s.getClientCount());
            p[0].close();
            s.stop();
        });

        test("after OPPONENT_LEFT, PLAY_AGAIN finds a new opponent", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            p[1].crash();
            p[0].expect(Protocol.OPPONENT_LEFT, T);
            p[0].send(Protocol.PLAY_AGAIN);
            p[0].expect(Protocol.WAITING, T);
            try (StubClient c = stub(s)) {
                c.login("Carol");
                assertEquals("START X Carol", p[0].expect(Protocol.START, T).toString());
            }
            p[0].close();
            s.stop();
        });

        test("waiting player disconnects -> removed from lobby", () -> {
            TicTacToeServer s = newServer();
            StubClient a = stub(s);
            a.login("Alice");
            a.expect(Protocol.WAITING, T);
            a.crash();
            waitFor(() -> s.getClientCount() == 0, T);
            try (StubClient b = stub(s)) {
                b.login("Bob");
                b.expect(Protocol.WAITING, T);  // must NOT be paired with the dead Alice
            }
            s.stop();
        });

        test("graceful server stop -> client told 'shut down'", () -> {
            TicTacToeServer s = newServer();
            RecordingListener l = new RecordingListener();
            ServerConnection c = new ServerConnection(l);
            c.connect("localhost", s.getPort(), "Ann");
            l.expect("waiting", T);
            s.stop();
            assertTrue(l.expect("disconnected", T).startsWith("disconnected true"), "shutdown flag");
            assertFalse(c.isConnected(), "connection closed");
        });

        test("server crash (no SHUTDOWN) -> client detects lost connection", () -> {
            TicTacToeServer s = newServer();
            RecordingListener l = new RecordingListener();
            ServerConnection c = new ServerConnection(l);
            c.connect("localhost", s.getPort(), "Ann");
            l.expect("waiting", T);
            s.crash();
            assertTrue(l.expect("disconnected", T).startsWith("disconnected false"), "unexpected loss");
        });

        test("server restarted on same port -> client can reconnect", () -> {
            TicTacToeServer s = newServer();
            int port = s.getPort();
            RecordingListener l = new RecordingListener();
            ServerConnection c = new ServerConnection(l);
            c.connect("localhost", port, "Ann");
            l.expect("waiting", T);
            s.crash();
            l.expect("disconnected", T);
            TicTacToeServer s2 = new TicTacToeServer(port);
            s2.start();
            RecordingListener l2 = new RecordingListener();
            ServerConnection c2 = new ServerConnection(l2);
            c2.connect("localhost", port, "Ann");
            l2.expect("welcome Ann", T);
            l2.expect("waiting", T);
            c2.disconnect();
            s2.stop();
        });

        test("server crash while client idle (stub) -> detected", () -> {
            StubServer srv = new StubServer();
            RecordingListener l = new RecordingListener();
            ServerConnection c = new ServerConnection(l);
            c.connect("localhost", srv.getPort(), "Ann");
            srv.expect("HELLO", T);
            srv.crash();
            l.expect("disconnected false", T);
        });

        if (quick) {
            System.out.println("  (skipping slow timeout tests in quick mode)");
            return;
        }

        test("frozen server (no data) -> client times out", () -> {
            try (StubServer srv = new StubServer()) {
                srv.setAutoPong(false);
                RecordingListener l = new RecordingListener();
                ServerConnection c = new ServerConnection(l);
                long t0 = System.currentTimeMillis();
                c.connect("localhost", srv.getPort(), "Ann");
                String e = l.expect("disconnected", Protocol.PEER_TIMEOUT_MS + 3000);
                long took = System.currentTimeMillis() - t0;
                assertTrue(e.contains("not responding"), e);
                assertTrue(took >= Protocol.PEER_TIMEOUT_MS - 200, "too early: " + took);
                System.out.println("        detected after " + took + " ms");
            }
        });

        test("frozen client (no heartbeat) -> server drops it, opponent told", () -> {
            TicTacToeServer s = newServer();
            StubClient[] p = pair(s, "Alice", "Bob");
            long t0 = System.currentTimeMillis();
            p[1].freeze();                       // Bob stops sending anything
            p[0].expect(Protocol.OPPONENT_LEFT, Protocol.PEER_TIMEOUT_MS + 3000);
            long took = System.currentTimeMillis() - t0;
            System.out.println("        detected after " + took + " ms");
            assertTrue(took >= Protocol.PEER_TIMEOUT_MS - 2500, "too early: " + took);
            p[0].close();
            s.stop();
        });
    }

    private static void waitFor(java.util.function.BooleanSupplier cond, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!cond.getAsBoolean() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
    }

    // =====================================================================
    // 6. Multithreaded load test
    // =====================================================================
    private static void loadTests(boolean quick) {
        section("Multithreaded load test (many concurrent games)");
        int[] sizes = quick ? new int[] {20} : new int[] {20, 100, 400};
        for (int clients : sizes) {
            test(clients + " concurrent clients (" + clients / 2 + " games)", () -> runLoad(clients));
        }
    }

    private static void runLoad(int clients) throws Exception {
        TicTacToeServer s = newServer();
        ExecutorService pool = Executors.newFixedThreadPool(clients);
        CountDownLatch done = new CountDownLatch(clients);
        AtomicInteger finished = new AtomicInteger();
        AtomicInteger errors = new AtomicInteger();
        List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
        long t0 = System.nanoTime();

        for (int i = 0; i < clients; i++) {
            final String name = "P" + i;
            pool.execute(() -> {
                try (StubClient c = stub(s)) {
                    c.login(name);
                    Message start = c.expect(Protocol.START, 30000);
                    boolean isX = start.arg(0).equals("X");
                    int[] myMoves = isX ? new int[] {0, 1, 2} : new int[] {3, 4};
                    int k = 0;
                    while (true) {
                        Message m = c.next(30000);
                        if (m == null || m == StubClient.EOF) {
                            errors.incrementAndGet();
                            break;
                        }
                        if (m.is(Protocol.YOUR_TURN)) {
                            long sent = System.nanoTime();
                            c.send("MOVE " + myMoves[k++]);
                            Message moved = c.expect(Protocol.MOVED, 30000);
                            latencies.add((System.nanoTime() - sent) / 1000);
                            if (moved.intArg(1, -1) != myMoves[k - 1]) {
                                errors.incrementAndGet();
                            }
                        } else if (m.is(Protocol.GAME_OVER)) {
                            String expected = isX ? Protocol.RESULT_WIN : Protocol.RESULT_LOSE;
                            if (!m.arg(0).equals(expected)) {
                                errors.incrementAndGet();
                            }
                            finished.incrementAndGet();
                            break;
                        } else if (m.is(Protocol.INVALID) || m.is(Protocol.ERROR)) {
                            errors.incrementAndGet();
                        }
                    }
                } catch (Throwable t) {
                    errors.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }
        boolean allDone = done.await(120, TimeUnit.SECONDS);
        long totalMs = (System.nanoTime() - t0) / 1_000_000;
        pool.shutdownNow();
        int games = s.getGamesFinished();
        s.stop();

        List<Long> sorted = new ArrayList<>(latencies);
        Collections.sort(sorted);
        double avg = sorted.stream().mapToLong(Long::longValue).average().orElse(0) / 1000.0;
        double p95 = sorted.isEmpty() ? 0 : sorted.get((int) (sorted.size() * 0.95) - (sorted.size() > 1 ? 1 : 0)) / 1000.0;
        double max = sorted.isEmpty() ? 0 : sorted.get(sorted.size() - 1) / 1000.0;
        System.out.printf("        clients=%d games=%d moves=%d total=%d ms  move latency avg=%.2f ms p95=%.2f ms max=%.2f ms errors=%d%n",
                clients, games, sorted.size(), totalMs, avg, p95, max, errors.get());

        assertTrue(allDone, "not all clients finished in time");
        assertEquals(0, errors.get());
        assertEquals(clients, finished.get());
        assertEquals(clients / 2, games);
    }
}
