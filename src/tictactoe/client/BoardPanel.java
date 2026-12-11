package tictactoe.client;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.IntConsumer;

import javax.swing.JPanel;

import tictactoe.common.Board;
import tictactoe.common.Mark;

/**
 * Draws the 3x3 board and turns mouse clicks into cell numbers.
 * Only clicks on empty cells while it is our turn are forwarded.
 */
public class BoardPanel extends JPanel {

    static final Color BACKGROUND = new Color(0xF7F4EE);
    static final Color GRID = new Color(0x3B3B3B);
    static final Color X_COLOR = new Color(0x1F6FB2);
    static final Color O_COLOR = new Color(0xD1495B);
    static final Color HOVER = new Color(0xE6E0D4);
    static final Color WIN_BG = new Color(0xFFE08A);

    private final Board board = new Board();
    private IntConsumer onCellClicked = c -> { };
    private boolean active;          // true while it is our turn
    private int hoverCell = -1;
    private int[] winningLine;

    public BoardPanel() {
        setPreferredSize(new Dimension(360, 360));
        setBackground(BACKGROUND);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int cell = cellAt(e.getX(), e.getY());
                if (active && cell >= 0 && board.isLegal(cell)) {
                    onCellClicked.accept(cell);
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                int cell = cellAt(e.getX(), e.getY());
                if (cell != hoverCell) {
                    hoverCell = cell;
                    boolean clickable = active && cell >= 0 && board.isLegal(cell);
                    setCursor(Cursor.getPredefinedCursor(clickable ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hoverCell = -1;
                repaint();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public void setOnCellClicked(IntConsumer handler) {
        this.onCellClicked = handler;
    }

    public void setActive(boolean active) {
        this.active = active;
        repaint();
    }

    public void setCell(int cell, Mark mark) {
        board.set(cell, mark);
        repaint();
    }

    public void setWinningLine(int[] line) {
        this.winningLine = line;
        repaint();
    }

    public void clear() {
        board.reset();
        winningLine = null;
        repaint();
    }

    /** The board as the client currently sees it (for tests). */
    public String boardString() {
        return board.toString();
    }

    private int boardSize() {
        return Math.min(getWidth(), getHeight()) - 20;
    }

    private int originX() {
        return (getWidth() - boardSize()) / 2;
    }

    private int originY() {
        return (getHeight() - boardSize()) / 2;
    }

    private int cellAt(int x, int y) {
        int size = boardSize();
        int cs = size / 3;
        int cx = (x - originX()) / cs;
        int cy = (y - originY()) / cs;
        if (x < originX() || y < originY() || cx > 2 || cy > 2) {
            return -1;
        }
        return cy * 3 + cx;
    }

    private boolean inWinningLine(int cell) {
        if (winningLine == null) {
            return false;
        }
        for (int c : winningLine) {
            if (c == cell) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int size = boardSize();
        int cs = size / 3;
        int ox = originX();
        int oy = originY();

        // cell backgrounds (hover / winning line)
        for (int i = 0; i < Board.SIZE; i++) {
            int x = ox + (i % 3) * cs;
            int y = oy + (i / 3) * cs;
            if (inWinningLine(i)) {
                g.setColor(WIN_BG);
                g.fillRect(x, y, cs, cs);
            } else if (active && i == hoverCell && board.isLegal(i)) {
                g.setColor(HOVER);
                g.fillRect(x, y, cs, cs);
            }
        }

        // grid
        g.setColor(GRID);
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int k = 1; k <= 2; k++) {
            g.drawLine(ox + k * cs, oy + 6, ox + k * cs, oy + 3 * cs - 6);
            g.drawLine(ox + 6, oy + k * cs, ox + 3 * cs - 6, oy + k * cs);
        }

        // marks
        int pad = cs / 5;
        g.setStroke(new BasicStroke(Math.max(6f, cs / 11f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < Board.SIZE; i++) {
            int x = ox + (i % 3) * cs;
            int y = oy + (i / 3) * cs;
            Mark m = board.get(i);
            if (m == Mark.X) {
                g.setColor(X_COLOR);
                g.drawLine(x + pad, y + pad, x + cs - pad, y + cs - pad);
                g.drawLine(x + cs - pad, y + pad, x + pad, y + cs - pad);
            } else if (m == Mark.O) {
                g.setColor(O_COLOR);
                g.drawOval(x + pad, y + pad, cs - 2 * pad, cs - 2 * pad);
            }
        }
        g.dispose();
    }
}
