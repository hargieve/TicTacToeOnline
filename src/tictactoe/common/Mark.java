package tictactoe.common;

/** The content of one board cell / the symbol a player plays with. */
public enum Mark {
    X('X'), O('O'), EMPTY('-');

    private final char symbol;

    Mark(char symbol) {
        this.symbol = symbol;
    }

    public char symbol() {
        return symbol;
    }

    /** The other player's mark (X <-> O). EMPTY stays EMPTY. */
    public Mark opponent() {
        switch (this) {
            case X: return O;
            case O: return X;
            default: return EMPTY;
        }
    }

    /** Parses "X" or "O" (case-insensitive). Anything else gives EMPTY. */
    public static Mark fromString(String s) {
        if ("X".equalsIgnoreCase(s)) {
            return X;
        }
        if ("O".equalsIgnoreCase(s)) {
            return O;
        }
        return EMPTY;
    }
}
