package eu.amadeos.gameengine.tile;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChainTest {
    /** Right along the row; at column 4 down one row, then left. */
    static final Walker.Steering ZIGZAG = (col, row, heading) -> {
        if (heading == Direction.DOWN) return Direction.LEFT;
        if (col == 4 && heading == Direction.RIGHT) return Direction.DOWN;
        return heading;
    };

    // --8<-- [start:test-chain]
    @Test
    void theBodyFollowsTheHeadsTrail() {
        Chain chain = Chain.line(new Cell(2, 0), Direction.LEFT, 3);      // head at 2, body at 1 and 0
        assertEquals(Direction.RIGHT, chain.heading(0), "before its first step it heads away from its neck");
        chain.advance(0.5, ZIGZAG);
        assertEquals(2.5, chain.x(0), 1e-9);
        assertEquals(0.5, chain.x(2), 1e-9, "every segment half way into the cell in front");
        chain.advance(2.0, ZIGZAG);                                          // head at 4, down half a row
        assertEquals(4, chain.x(0), 1e-9);
        assertEquals(0.5, chain.y(0), 1e-9);
        assertEquals(3.5, chain.x(1), 1e-9, "the neck still on the row: no corner cut");
        assertEquals(0, chain.y(1), 1e-9);
        chain.advance(1.0, ZIGZAG);
        assertEquals(List.of(new Cell(4, 1), new Cell(4, 0), new Cell(3, 0)), chain.cells(), "the cells they leave");
        assertEquals(0.5, chain.progress(), 1e-9);
        assertEquals(Direction.LEFT, chain.heading(0));
        assertEquals(Direction.DOWN, chain.heading(1), "the neck goes round the corner");
        assertEquals(Direction.RIGHT, chain.heading(2), "the tail has not reached it yet");
    }
    // --8<-- [end:test-chain]

    @Test
    void aSteeringCanStopTheHead() {
        Chain chain = Chain.line(new Cell(0, 0), Direction.LEFT, 2);
        Walker.Steering wall = (col, row, heading) -> col < 2 ? Direction.RIGHT : null;
        assertEquals(2, chain.advance(5, wall), 1e-9);
        assertEquals(new Cell(2, 0), chain.head());
        assertNull(chain.heading());
        assertEquals(chain.cell(1), chain.target(1), "standing: a segment's target is its own cell");
    }

    // --8<-- [start:test-split]
    @Test
    void aHitSplitsTheChainInTwo() {
        Chain chain = Chain.line(new Cell(5, 0), Direction.LEFT, 5);       // 5 4 3 2 1
        chain.advance(0.25, ZIGZAG);
        Chain.Parts parts = chain.split(2);
        assertEquals(new Cell(3, 0), parts.lost());
        assertEquals(List.of(new Cell(5, 0), new Cell(4, 0)), parts.front().cells());
        assertEquals(0.25, parts.front().progress(), 1e-9, "the front goes on where it was");
        assertEquals(List.of(new Cell(2, 0), new Cell(1, 0)), parts.back().cells());
        assertEquals(0, parts.back().progress(), "the back stops at its centres");
        assertNull(parts.back().heading());
        assertEquals(Direction.RIGHT, parts.back().heading(0), "and its new head looks the way it went");
        assertEquals(5, chain.length(), "the chain itself is left as it was");
    }
    // --8<-- [end:test-split]

    @Test
    void aHitAtTheHeadOrTheTailLeavesOnePart() {
        Chain chain = Chain.line(new Cell(5, 0), Direction.LEFT, 3);
        assertNull(chain.split(0).front());
        assertEquals(2, chain.split(0).back().length());
        assertNull(chain.split(2).back());
        assertNull(Chain.line(new Cell(0, 0), Direction.UP, 1).split(0).front());
    }

    @Test
    void theNewHeadAsksItsSteeringAtOnce() {
        Chain chain = Chain.line(new Cell(5, 0), Direction.LEFT, 4);
        chain.advance(0.4, ZIGZAG);
        Chain back = chain.split(1).back();
        Direction[] asked = new Direction[1];
        back.advance(0.5, (col, row, heading) -> {
            asked[0] = heading;
            return Direction.DOWN;                  // the lost segment's cell is blocked now: down instead
        });
        assertEquals(Direction.RIGHT, asked[0]);
        assertEquals(3, back.x(0), 1e-9);
        assertEquals(0.5, back.y(0), 1e-9);
    }

    @Test
    void segmentNearFindsTheFirstWithinTheRadius() {
        Chain chain = Chain.line(new Cell(5, 3), Direction.LEFT, 4);       // 5 4 3 2 on row 3
        assertEquals(2, chain.segmentNear(3.2, 3.1, 0.5));
        assertEquals(-1, chain.segmentNear(3.5, 4.5, 0.5));
        assertEquals(0, chain.segmentNear(4.5, 3, 0.5), "head first when two are in reach");
    }

    @Test
    void segmentsMustTouch() {
        assertThrows(IllegalArgumentException.class, () -> new Chain(List.of(new Cell(0, 0), new Cell(2, 0))));
        assertThrows(IllegalArgumentException.class, () -> new Chain(List.of()));
    }
}
