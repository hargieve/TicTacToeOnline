package tictactoe.common;

/**
 * The 3x3 Tic-tac-toe board (pure game logic, no networking, no GUI).
 * Cells are numbered 0..8, row by row:
 * <pre>
 *  0 | 1 | 2
 *  3 | 4 | 5
 *  6 | 7 | 8
 * </pre>
 * Used by the server as the single source of truth, and by the client
 * to mirror the state it receives.
 */
public class Board {

    /** All 8 lines that win the game. */
    public static final int[][] LINES = {
        {0, 1, 2}, {3, 4, 5}, {6, 7, 8},   // rows
        {0, 3, 6}, {1, 4, 7}, {2, 5, 8},   // columns
        {0, 4, 8}, {2, 4, 6}               // diagonals
    };

    public static final int SIZE = 9;

    private final Mark[] cells = new Mark[SIZE];

    public Board() {
        reset();
    }

    /** Empties all cells. */
    public final void reset() {
        for (int i = 0; i < SIZE; i++) {
            cells[i] = Mark.EMPTY;
        }
    }

    public Mark get(int cell) {
        checkIndex(cell);
        return cells[cell];
    }

    /** True if the index is 0..8 and the cell is still empty. */
    public boolean isLegal(int cell) {
        return cell >= 0 && cell < SIZE && cells[cell] == Mark.EMPTY;
    }

    /**
     * Places a mark.
     *
     * @throws IllegalArgumentException when the move is not legal
     */
    public void place(int cell, Mark mark) {
        if (mark == null || mark == Mark.EMPTY) {
            throw new IllegalArgumentException("Mark must be X or O");
        }
        if (!isLegal(cell)) {
            throw new IllegalArgumentException("Cell " + cell + " is not available");
        }
        cells[cell] = mark;
    }

    /** Sets a cell without rules (used by the client to mirror the server). */
    public void set(int cell, Mark mark) {
        checkIndex(cell);
        cells[cell] = mark == null ? Mark.EMPTY : mark;
    }

    /** Returns X or O if that player has three in a row, otherwise EMPTY. */
    public Mark winner() {
        int[] line = winningLine();
        return line == null ? Mark.EMPTY : cells[line[0]];
    }

    /** Returns the three cells of the winning line, or null if nobody has won. */
    public int[] winningLine() {
        for (int[] line : LINES) {
            Mark m = cells[line[0]];
            if (m != Mark.EMPTY && m == cells[line[1]] && m == cells[line[2]]) {
                return line.clone();
            }
        }
        return null;
    }

    public boolean isFull() {
        for (Mark m : cells) {
            if (m == Mark.EMPTY) {
                return false;
            }
        }
        return true;
    }

    /** The game ends when somebody wins or the board is full. */
    public boolean isGameOver() {
        return winner() != Mark.EMPTY || isFull();
    }

    public int countEmpty() {
        int n = 0;
        for (Mark m : cells) {
            if (m == Mark.EMPTY) {
                n++;
            }
        }
        return n;
    }

    /** Compact form like "X-O------". */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(SIZE);
        for (Mark m : cells) {
            sb.append(m.symbol());
        }
        return sb.toString();
    }

    private static void checkIndex(int cell) {
        if (cell < 0 || cell >= SIZE) {
            throw new IndexOutOfBoundsException("Cell must be 0..8, got " + cell);
        }
    }
}
