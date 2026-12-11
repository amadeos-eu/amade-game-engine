package eu.amadeos.gameengine.tile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A chain of segments on a grid: a serpent, a worm, a train of wagons. The head walks from the centre of
 * one cell to the centre of the next, as a {@link Walker} does, and every other segment follows the trail:
 * while the head moves from its cell into the next, each segment moves from its own cell into the cell of
 * the segment in front of it. When the head arrives, every segment has moved up by one cell. So the body
 * never cuts a corner the head did not take, and two segments never share a cell.
 *
 * <p>Snake's body was a queue of cells that jumped one cell at a time. A chain glides: between two centres
 * each segment stands part of the way, {@link #progress()}, and {@link #x(int)} and {@link #y(int)} give
 * its position in cells (the centre of the cell in column 3, row 5 is (3, 5), as for the walker).
 *
 * <p>Where the head goes at a centre is not the chain's business: a {@link Walker.Steering} decides, the
 * same kind as a walker's. A chain may be {@linkplain #split split} where something hits it: the segments
 * in front go on as they were, the segments behind become a chain of their own, whose first segment is its
 * new head.
 *
 * <p>Cells may lie outside the playing field, e.g. a body that still trails above the top while its head
 * has come in. The chain does not know the field; the steering does.
 */
// --8<-- [start:chain]
public final class Chain {
    /** The cells of the segments, head first. */
    private final List<Cell> cells;
    /** The way the head goes from its cell; {@code null} while it stands at the centre. */
    private Direction heading;
    /** How far every segment is on its way to the next cell, 0 at a centre, below 1. */
    private double progress;
    /** The way of the head's last whole step, which the steering gets as the heading at a centre. */
    private Direction lastStep;

    /** A chain standing at the centres of {@code cells}, head first; each cell next to the one before it. */
    public Chain(List<Cell> cells) {
        if (cells.isEmpty()) throw new IllegalArgumentException("a chain needs a head");
        for (int i = 1; i < cells.size(); i++) {
            if (!adjacent(cells.get(i - 1), cells.get(i))) {
                throw new IllegalArgumentException("not next to each other: " + cells.get(i - 1) + ", " + cells.get(i));
            }
        }
        this.cells = new ArrayList<>(cells);
    }

    /**
     * A straight chain of {@code length} segments: the head at {@code head}, the rest of it trailing in
     * {@code towardsTail}, e.g. {@link Direction#UP} for a chain whose body is still above the field.
     */
    public static Chain line(Cell head, Direction towardsTail, int length) {
        if (length < 1) throw new IllegalArgumentException("a chain needs a head");
        List<Cell> cells = new ArrayList<>(length);
        Cell cell = head;
        for (int i = 0; i < length; i++) {
            cells.add(cell);
            cell = cell.next(towardsTail);
        }
        return new Chain(cells);
    }

    /**
     * Moves the head {@code distance} cells along, asking {@code steering} at every centre it reaches, the
     * body following; returns the distance actually moved, less if the steering stopped the head. The
     * steering must not send the head back into the cell of the segment behind it.
     */
    public double advance(double distance, Walker.Steering steering) {
        double left = distance;
        while (left > 0) {
            if (heading == null) {
                Cell head = cells.getFirst();
                heading = steering.choose(head.col(), head.row(), lastStep());
                if (heading == null) break;
            }
            double step = Math.min(1 - progress, left);
            progress += step;
            left -= step;
            if (progress >= 1 - 1e-12) {
                // Arrived: every segment takes the cell in front of it, the head the new one.
                cells.addFirst(cells.getFirst().next(heading));
                cells.removeLast();
                lastStep = heading;
                heading = null;
                progress = 0;
            }
        }
        return distance - left;
    }
    // --8<-- [end:chain]

    private Direction lastStep() {
        return lastStep != null ? lastStep : guessedHeading();
    }

    /** Before its first step, a chain heads away from its second segment. */
    private Direction guessedHeading() {
        if (cells.size() < 2) return null;
        Cell head = cells.get(0);
        Cell neck = cells.get(1);
        for (Direction d : Direction.values()) {
            if (neck.next(d).equals(head)) return d;
        }
        return null;
    }

    // --8<-- [start:split]
    /**
     * Splits the chain at segment {@code index}, which is lost (it was hit). The segments in front keep
     * going as they were; the ones behind stop at the centres of their cells and become a chain of their own,
     * whose head will ask its steering at once. Either part may be missing: hit at the head, there is no
     * front; hit at the tail, no back. This chain is left as it was.
     */
    public Parts split(int index) {
        if (index < 0 || index >= cells.size()) throw new IndexOutOfBoundsException(index);
        Chain front = null;
        if (index > 0) {
            front = new Chain(cells.subList(0, index));
            front.heading = heading;
            front.progress = progress;
            front.lastStep = lastStep;
        }
        Chain back = null;
        if (index < cells.size() - 1) {
            back = new Chain(cells.subList(index + 1, cells.size()));
            // Its new head heads where it was going: into the cell of the lost segment.
            back.lastStep = direction(cells.get(index + 1), cells.get(index));
        }
        return new Parts(front, cells.get(index), back);
    }

    /** What is left of a chain after {@link #split}: either part may be {@code null}. */
    public record Parts(Chain front, Cell lost, Chain back) {
    }
    // --8<-- [end:split]

    /** Segments, the head included. */
    public int length() {
        return cells.size();
    }

    /** The cells of the segments, head first; read only. */
    public List<Cell> cells() {
        return Collections.unmodifiableList(cells);
    }

    public Cell head() {
        return cells.getFirst();
    }

    /** The cell segment {@code index} is in or leaving. */
    public Cell cell(int index) {
        return cells.get(index);
    }

    /** The cell segment {@code index} is moving into; its own cell while the chain stands. */
    public Cell target(int index) {
        if (heading == null) return cells.get(index);
        return index == 0 ? cells.getFirst().next(heading) : cells.get(index - 1);
    }

    /** The cell nearer to where segment {@code index} is drawn: its own up to halfway, then its target. */
    public Cell nearest(int index) {
        return progress < 0.5 ? cell(index) : target(index);
    }

    /** The column of segment {@code index}, part of the way to its target. */
    public double x(int index) {
        Cell from = cells.get(index);
        return from.col() + (target(index).col() - from.col()) * progress;
    }

    public double y(int index) {
        Cell from = cells.get(index);
        return from.row() + (target(index).row() - from.row()) * progress;
    }

    /** The way segment {@code index} is going, for drawing: towards the segment in front, or the head's way. */
    public Direction heading(int index) {
        if (heading == null) {
            return index == 0 ? lastStep() : direction(cells.get(index), cells.get(index - 1));
        }
        return index == 0 ? heading : direction(cells.get(index), cells.get(index - 1));
    }

    /** The way the head goes now; {@code null} while it stands at a centre. */
    public Direction heading() {
        return heading;
    }

    /** How far all segments are between two centres: 0 at the centres, up to 1. */
    public double progress() {
        return progress;
    }

    /**
     * The first segment, from the head, whose centre lies within {@code radius} cells of {@code x}, {@code y};
     * -1 if none. For a shot or a collision with something round.
     */
    public int segmentNear(double x, double y, double radius) {
        double r2 = radius * radius;
        for (int i = 0; i < cells.size(); i++) {
            double dx = x(i) - x;
            double dy = y(i) - y;
            if (dx * dx + dy * dy <= r2) return i;
        }
        return -1;
    }

    private static boolean adjacent(Cell a, Cell b) {
        return Math.abs(a.col() - b.col()) + Math.abs(a.row() - b.row()) == 1;
    }

    private static Direction direction(Cell from, Cell to) {
        for (Direction d : Direction.values()) {
            if (from.next(d).equals(to)) return d;
        }
        throw new IllegalStateException(from + " is not next to " + to);
    }
}
