package tictactoe.test;

import java.util.ArrayList;
import java.util.List;

/**
 * A tiny dependency-free test framework (so the project builds with plain javac,
 * no Maven/JUnit download needed). Each test is a named block; a failed
 * assertion throws AssertionError and the runner records it.
 */
public final class MiniTest {

    /** A test body that may throw anything. */
    @FunctionalInterface
    public interface TestBody {
        void run() throws Exception;
    }

    private static final List<String> FAILURES = new ArrayList<>();
    private static int passed;
    private static int failed;

    private MiniTest() { }

    public static void section(String title) {
        System.out.println();
        System.out.println("== " + title + " ==");
    }

    public static void test(String name, TestBody body) {
        long start = System.nanoTime();
        try {
            body.run();
            passed++;
            System.out.printf("  PASS  %-62s %6d ms%n", name, (System.nanoTime() - start) / 1_000_000);
        } catch (Throwable t) {
            failed++;
            String msg = name + " -> " + t;
            FAILURES.add(msg);
            System.out.printf("  FAIL  %-62s %s%n", name, t);
        }
    }

    public static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertFalse(boolean condition, String message) {
        assertTrue(!condition, message);
    }

    public static void assertEquals(Object expected, Object actual) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    public static void assertThrows(Class<? extends Throwable> type, TestBody body) {
        try {
            body.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) {
                return;
            }
            throw new AssertionError("expected " + type.getSimpleName() + " but got " + t);
        }
        throw new AssertionError("expected " + type.getSimpleName() + " but nothing was thrown");
    }

    public static int passed() {
        return passed;
    }

    public static int failed() {
        return failed;
    }

    public static List<String> failures() {
        return FAILURES;
    }
}
