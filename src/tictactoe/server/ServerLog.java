package tictactoe.server;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Very small timestamped logger for the server console. */
public final class ServerLog {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    /** Tests switch this off to keep their output readable. */
    private static volatile boolean enabled = true;

    private ServerLog() { }

    public static void setEnabled(boolean on) {
        enabled = on;
    }

    public static void info(String msg) {
        if (enabled) {
            System.out.println("[" + LocalTime.now().format(TIME) + "] "
                    + "[" + Thread.currentThread().getName() + "] " + msg);
        }
    }

    public static void error(String msg, Throwable t) {
        if (enabled) {
            System.err.println("[" + LocalTime.now().format(TIME) + "] ERROR " + msg
                    + (t == null ? "" : " (" + t.getClass().getSimpleName() + ": " + t.getMessage() + ")"));
        }
    }
}
