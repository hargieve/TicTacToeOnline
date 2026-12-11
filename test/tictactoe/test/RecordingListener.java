package tictactoe.test;

import java.util.Arrays;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import tictactoe.client.ServerListener;
import tictactoe.common.Mark;

/**
 * A ServerListener that just records every callback as a string such as
 * "start X Bob" or "disconnected false ...". Stands in for the GUI in tests.
 */
public class RecordingListener implements ServerListener {

    private final BlockingQueue<String> events = new LinkedBlockingQueue<>();

    private void add(String s) {
        events.add(s);
    }

    /** Waits for an event starting with the prefix, skipping others. */
    public String expect(String prefix, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        StringBuilder skipped = new StringBuilder();
        while (System.currentTimeMillis() < deadline) {
            String e = events.poll(deadline - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
            if (e == null) {
                break;
            }
            if (e.startsWith(prefix)) {
                return e;
            }
            skipped.append(e).append("; ");
        }
        throw new AssertionError("No event '" + prefix + "' within " + timeoutMs + " ms; got [" + skipped + "]");
    }

    @Override public void onWelcome(String name) { add("welcome " + name); }
    @Override public void onWaiting() { add("waiting"); }
    @Override public void onGameStart(Mark myMark, String opponent) { add("start " + myMark + " " + opponent); }
    @Override public void onTurn(boolean myTurn) { add("turn " + myTurn); }
    @Override public void onMoved(Mark mark, int cell) { add("moved " + mark + " " + cell); }
    @Override public void onInvalid(String reason) { add("invalid " + reason); }
    @Override public void onGameOver(String result, int[] line) {
        add("gameover " + result + " " + (line == null ? "null" : Arrays.toString(line)));
    }
    @Override public void onScore(int me, int opp, int draws) { add("score " + me + " " + opp + " " + draws); }
    @Override public void onChat(String from, String text) { add("chat " + from + "|" + text); }
    @Override public void onInfo(String text) { add("info " + text); }
    @Override public void onOpponentLeft() { add("opponentleft"); }
    @Override public void onError(String text) { add("error " + text); }
    @Override public void onDisconnected(String reason, boolean shutdown) { add("disconnected " + shutdown + " " + reason); }
}
