package tictactoe.common;

import java.util.Arrays;

/**
 * One protocol message: a command plus its arguments.
 * Immutable; build one with {@link #of(String, Object...)} or {@link #parse(String)}.
 */
public final class Message {

    private final String command;
    private final String[] args;

    private Message(String command, String[] args) {
        this.command = command;
        this.args = args;
    }

    /** Creates a message from a command and arguments (converted with toString). */
    public static Message of(String command, Object... args) {
        String[] a = new String[args.length];
        for (int i = 0; i < args.length; i++) {
            a[i] = String.valueOf(args[i]);
        }
        return new Message(command, a);
    }

    /**
     * Parses one received line.
     * CHAT is special: from the client it has one free-text argument,
     * from the server it has a sender name plus one free-text argument.
     *
     * @param line      the raw line (without the trailing newline)
     * @param fromServer true when the line was sent by the server
     * @return the parsed message, or null when the line is empty
     */
    public static Message parse(String line, boolean fromServer) {
        if (line == null) {
            return null;
        }
        String trimmed = line.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        int space = trimmed.indexOf(' ');
        String cmd = (space < 0 ? trimmed : trimmed.substring(0, space)).toUpperCase();
        String rest = space < 0 ? "" : trimmed.substring(space + 1).trim();

        if (Protocol.CHAT.equals(cmd) || Protocol.INFO.equals(cmd)
                || Protocol.ERROR.equals(cmd) || Protocol.INVALID.equals(cmd)) {
            if (Protocol.CHAT.equals(cmd) && fromServer) {
                int sp = rest.indexOf(' ');
                if (sp < 0) {
                    return new Message(cmd, new String[] {rest, ""});
                }
                return new Message(cmd, new String[] {rest.substring(0, sp), rest.substring(sp + 1)});
            }
            return new Message(cmd, rest.isEmpty() ? new String[0] : new String[] {rest});
        }
        String[] a = rest.isEmpty() ? new String[0] : rest.split("\\s+");
        return new Message(cmd, a);
    }

    public String command() {
        return command;
    }

    public int argCount() {
        return args.length;
    }

    /** Returns argument i, or "" when it does not exist. */
    public String arg(int i) {
        return i < args.length ? args[i] : "";
    }

    /** Returns argument i as an int, or the fallback if missing or not a number. */
    public int intArg(int i, int fallback) {
        try {
            return Integer.parseInt(arg(i));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public boolean is(String cmd) {
        return command.equals(cmd);
    }

    /** The wire format of this message (without the newline). */
    @Override
    public String toString() {
        if (args.length == 0) {
            return command;
        }
        return command + " " + String.join(" ", args);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Message)) {
            return false;
        }
        Message m = (Message) o;
        return command.equals(m.command) && Arrays.equals(args, m.args);
    }

    @Override
    public int hashCode() {
        return 31 * command.hashCode() + Arrays.hashCode(args);
    }
}
