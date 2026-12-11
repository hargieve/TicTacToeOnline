package tictactoe.client;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import tictactoe.common.Protocol;
import tictactoe.server.ServerLog;
import tictactoe.server.TicTacToeServer;
import tictactoe.test.StubClient;

/**
 * GUI system test: drives the real Swing client with java.awt.Robot
 * (real mouse clicks and key presses), checks what the windows show,
 * and saves screenshots to the folder given as argument.
 *
 * <p>Needs a display. On a headless Linux machine run it with xvfb-run.</p>
 */
public final class GuiDemo {

    private static Robot robot;
    private static File outDir;

    private GuiDemo() { }

    public static void main(String[] args) throws Exception {
        outDir = new File(args.length > 0 ? args[0] : "screenshots");
        outDir.mkdirs();
        ServerLog.setEnabled(false);
        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        robot = new Robot();
        robot.setAutoDelay(40);

        TicTacToeServer server = new TicTacToeServer(0);
        server.start();
        int port = server.getPort();

        // ---- 1. connect dialog ----
        GameFrame alice = onEdt(() -> new GameFrame("localhost", port, "Alice"));
        onEdtVoid(() -> {
            alice.setLocation(20, 20);
            alice.setVisible(true);
        });
        SwingUtilities.invokeLater(alice::askAndConnect);
        pause(800);
        shot("01_connect_dialog");
        // press Enter = "Connect" (default button)
        key(KeyEvent.VK_ENTER);
        pause(800);
        check(alice.getStatusText().contains("Waiting"), "Alice should be waiting");
        shot("02_waiting_for_opponent");

        // ---- 2. second player joins, play a game with real mouse clicks ----
        GameFrame bob = onEdt(() -> new GameFrame("localhost", port, "Bob"));
        onEdtVoid(() -> {
            bob.setLocation(alice.getX() + alice.getWidth() + 20, 20);
            bob.setVisible(true);
            bob.connect("localhost", port, "Bob");
        });
        pause(1000);
        check(alice.getStatusText().startsWith("Your turn"), "Alice (X) starts: " + alice.getStatusText());

        click(alice, 4);
        click(bob, 0);
        click(alice, 2);
        shot("03_game_in_progress");
        // Alice clicks again although it is Bob's turn: nothing must happen
        click(alice, 8);
        check(alice.getBoardPanel().boardString().charAt(8) == '-', "out-of-turn click must be ignored");

        typeChat(alice, "good luck bob");
        typeChat(bob, "thanks you too");
        click(bob, 1);
        click(alice, 6);             // X: 2,4,6 -> diagonal win
        pause(600);
        check(alice.getStatusText().startsWith("You win"), "Alice should win: " + alice.getStatusText());
        check(bob.getStatusText().startsWith("You lose"), "Bob should lose: " + bob.getStatusText());
        check(alice.getBoardPanel().boardString().equals("OOX-X-X--"), "board " + alice.getBoardPanel().boardString());
        shot("04_game_over_win");

        // ---- 3. rematch ----
        clickButton(alice, "Play again");
        clickButton(bob, "Play again");
        pause(600);
        check(bob.getStatusText().startsWith("Your turn"), "Bob starts the rematch: " + bob.getStatusText());
        shot("05_rematch_started");

        // ---- 4. client down: opponent program dies without saying QUIT ----
        // (Alice and Bob leave politely first; Dave is a stub whose socket we cut)
        onEdtVoid(() -> {
            bob.disconnect();
            alice.disconnect();
            bob.dispose();
            alice.dispose();
        });
        pause(500);

        GameFrame aliceAgain = onEdt(() -> new GameFrame("localhost", port, "Alice"));
        onEdtVoid(() -> {
            aliceAgain.setLocation(20, 20);
            aliceAgain.setVisible(true);
            aliceAgain.connect("localhost", port, "Alice");
        });
        pause(800);
        StubClient dave = new StubClient("localhost", port).withHeartbeat();
        dave.login("Dave");
        dave.expect(Protocol.START, 3000);
        pause(500);
        click(aliceAgain, 0);
        dave.expect(Protocol.YOUR_TURN, 3000);
        dave.send("MOVE 4");
        pause(400);
        dave.crash();                       // Dave's program dies (no QUIT)
        pause(800);
        check(aliceAgain.getStatusText().contains("opponent disconnected"), "opponent left: " + aliceAgain.getStatusText());
        shot("06_opponent_disconnected");

        // ---- 5. server down ----
        server.crash();                     // server process dies (no SHUTDOWN)
        pause(1200);
        check(aliceAgain.getStatusText().startsWith("Disconnected"), "server down: " + aliceAgain.getStatusText());
        shot("07_server_down");
        key(KeyEvent.VK_ENTER);              // close the warning dialog
        pause(400);

        // ---- 6. reconnect while server is still down ----
        onEdtVoid(() -> aliceAgain.connect("localhost", port, "Alice"));
        pause(1200);
        shot("08_cannot_connect");
        key(KeyEvent.VK_ENTER);
        pause(300);

        System.out.println("GUI demo finished OK, screenshots in " + outDir.getAbsolutePath());
        System.exit(0);
    }

    // ------------------------------------------------------------------

    private static void click(GameFrame f, int cell) throws Exception {
        BoardPanel p = f.getBoardPanel();
        Point origin = onEdt(p::getLocationOnScreen);
        int w = p.getWidth();
        int h = p.getHeight();
        int size = Math.min(w, h) - 20;
        int cs = size / 3;
        int ox = (w - size) / 2;
        int oy = (h - size) / 2;
        int x = origin.x + ox + (cell % 3) * cs + cs / 2;
        int y = origin.y + oy + (cell / 3) * cs + cs / 2;
        robot.mouseMove(x, y);
        pause(80);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        pause(350);
    }

    private static void clickButton(GameFrame f, String text) throws Exception {
        javax.swing.AbstractButton b = onEdt(() -> findButton(f.getContentPane(), text));
        check(b != null, "button " + text);
        Point p = onEdt(b::getLocationOnScreen);
        robot.mouseMove(p.x + b.getWidth() / 2, p.y + b.getHeight() / 2);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        pause(300);
    }

    private static javax.swing.AbstractButton findButton(java.awt.Container c, String text) {
        for (java.awt.Component comp : c.getComponents()) {
            if (comp instanceof javax.swing.AbstractButton && text.equals(((javax.swing.AbstractButton) comp).getText())) {
                return (javax.swing.AbstractButton) comp;
            }
            if (comp instanceof java.awt.Container) {
                javax.swing.AbstractButton b = findButton((java.awt.Container) comp, text);
                if (b != null) {
                    return b;
                }
            }
        }
        return null;
    }

    private static void typeChat(GameFrame f, String text) throws Exception {
        javax.swing.JTextField field = onEdt(() -> findField(f.getContentPane()));
        Point p = onEdt(field::getLocationOnScreen);
        robot.mouseMove(p.x + 10, p.y + field.getHeight() / 2);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        pause(150);
        robot.setAutoDelay(5);
        for (char ch : text.toCharArray()) {
            int code = ch == ' ' ? KeyEvent.VK_SPACE : KeyEvent.getExtendedKeyCodeForChar(ch);
            robot.keyPress(code);
            robot.keyRelease(code);
        }
        robot.setAutoDelay(40);
        key(KeyEvent.VK_ENTER);
        pause(300);
    }

    private static javax.swing.JTextField findField(java.awt.Container c) {
        for (java.awt.Component comp : c.getComponents()) {
            if (comp instanceof javax.swing.JTextField) {
                return (javax.swing.JTextField) comp;
            }
            if (comp instanceof java.awt.Container) {
                javax.swing.JTextField t = findField((java.awt.Container) comp);
                if (t != null) {
                    return t;
                }
            }
        }
        return null;
    }

    private static void key(int code) {
        robot.keyPress(code);
        robot.keyRelease(code);
    }

    /** Screenshot of the area covered by all visible windows. */
    private static void shot(String name) throws Exception {
        robot.waitForIdle();
        Rectangle area = onEdt(() -> {
            Rectangle r = null;
            for (Window w : Window.getWindows()) {
                if (w.isShowing()) {
                    r = r == null ? w.getBounds() : r.union(w.getBounds());
                }
            }
            return r;
        });
        area.grow(6, 6);
        area = area.intersection(new Rectangle(java.awt.Toolkit.getDefaultToolkit().getScreenSize()));
        BufferedImage img = robot.createScreenCapture(area);
        ImageIO.write(img, "png", new File(outDir, name + ".png"));
        System.out.println("saved " + name);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            System.err.println("GUI CHECK FAILED: " + what);
            System.exit(1);
        }
    }

    private static void pause(long ms) throws InterruptedException {
        Thread.sleep(ms);
    }

    private interface Supplier<T> {
        T get() throws Exception;
    }

    private static <T> T onEdt(Supplier<T> s) throws Exception {
        Object[] box = new Object[1];
        Exception[] err = new Exception[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                box[0] = s.get();
            } catch (Exception e) {
                err[0] = e;
            }
        });
        if (err[0] != null) {
            throw err[0];
        }
        @SuppressWarnings("unchecked")
        T t = (T) box[0];
        return t;
    }

    private static void onEdtVoid(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }
}
