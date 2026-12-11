# 12. Mahjong

The third game of part I is a patience with tiles instead of cards: **Mahjong solitaire**. 144 tiles lie stacked in a building of several storeys. You take them off in pairs of the same face, but only tiles that are **free**: nothing lies on them, and they can slide out to the left or to the right. Clear the whole building and you have won.

The game looks like Solitaire with other pictures, and much of it is: a model of the rules, a presenter, a view that animates every change, undo by snapshots, best times. But it brings three new problems. Its pictures are **Chinese characters**, which the computer may have no font for. Its table has **depth**: tiles lie on tiles, and the mouse must find the one on top. And the hardest one: a random deal can be **impossible**, and the player would only find out after ten minutes of play. This chapter solves that with a trick that is worth knowing far beyond tile games: build the deal **backwards**.

<figure markdown>
![Mahjong while playing](images/mahjong/playing.png){ width="600" }
<figcaption>The Temple layout in the light theme. One tile is selected (teal), the gold pair is a hint.</figcaption>
</figure>

!!! abstract "What you will learn"
    - A **layout language**: buildings of tiles written as text, checked when they are read
    - **Neighbours computed once**: what lies on, beside and under each place, so the rules are a few array lookups
    - **Deals that can always be won**, built backwards, and why a row may only grow at its ends
    - **Game numbers**: one seed per game, so a deal can be played again and shared
    - **Glyph outlines**: Chinese characters as paths in a text file, so no CJK font is needed
    - **Depth on a flat screen**: offsets per layer, painting order, and hit testing from the top down
    - **Sprite caches** for many identical pictures, drawn 1:1 on screens of any scale
    - Helping a stuck player: **hints**, a **shuffle** that is solvable again, and a dialog with ways out

The complete game is in [amade-mahjong-game](https://github.com/amadeos-eu/amade-mahjong-game).

## The rules

1. 144 tiles lie in a **layout**: rows of tiles side by side, and layers of tiles on top of other tiles.
2. A tile is **free** if no tile lies on it, even partly, and if its left or its right side is open.
3. Click two free tiles that **match** and both go off the table. Tiles match if they show the same face. The four flowers match each other, and so do the four seasons.
4. The game is **won** when the table is empty. It is **stuck** when tiles are left but no two free tiles match.

The tile set has 42 faces. 34 of them come four times each: three suits from 1 to 9 (dots, bamboo, characters), four winds and three dragons. Flowers and seasons come once each, which makes 34 × 4 + 8 = 144.

<figure markdown>
![All 42 faces](images/mahjong/tiles.png){ width="500" }
<figcaption>Dots, bamboo, characters, winds and dragons, flowers and seasons. The small number in the corner helps players who do not read the characters.</figcaption>
</figure>

The comforts of the computer version: **undo** and **redo**, a **hint** (*H*), a **shuffle** when nothing goes any more, **game numbers** to play a deal again, **best times** per layout, and a **no-moves dialog** instead of a silent dead end.

## Step 1: Faces and how they match

A face is a number from 0 to 41, in the order of the picture above. That is all a tile is; like a card in Solitaire, a tile has no position and no state. `Tiles` answers questions about the numbers: the suit, the rank, and the one rule that matters most:

```java title="amade-mahjong-game · domain/Tiles.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/domain/Tiles.java:matches"
```

The trick is the **group**: a face that matches only itself is its own group; all flowers share the group of the first flower. Rule 3 becomes one comparison, and the deal and the shuffle below can sort faces into pairs by group without knowing about flowers at all.

## Step 2: Layouts as text

A layout is a building of places. A place is a `record Place(int column, int row, int layer)`. The unit is **half a tile**: a tile at column 4 covers columns 4 and 5. Half steps are what make the classic shapes possible: a top tile lying across four tiles below, a row that is shifted half a tile against its neighbours.

Writing 144 places by hand would be miserable. The game reads them from text files, one block per layer, `#` for a tile:

```text title="amade-mahjong-game · resources/layouts/temple.txt (start)"
# Temple: a wide base with wings, four storeys.
level classic
layer 0
.############.
...########...
..##########..
##############
```

`layer 3 1 1` would shift a layer by half a tile right and down. The parser is short, because the text format is simple:

```java title="amade-mahjong-game · domain/Layout.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/domain/Layout.java:parse"
```

The constructor of `Layout` then **checks** the building, so a mistake in a file fails at once with a clear message instead of in the middle of a game: the number of tiles must be even, two tiles may not overlap, and every tile above layer 0 must lie on something.

### Neighbours, computed once

The rules ask the same questions again and again: what lies on this place, who is its left and right neighbour, what lies under each of its four quarters? The answers never change for a layout, so the constructor works them out once and keeps them in arrays: `above[i]`, `left[i]`, `right[i]` and `below[i][quarter]`, each a list of place numbers.

With those arrays, rule 2 is almost the sentence from the rules:

```java title="amade-mahjong-game · domain/Board.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/domain/Board.java:free"
```

A `Board` is a layout, the face on each place, and which places still hold a tile. `remove(a, b)` checks `canRemove` itself, like `move` in Solitaire: the model protects its rules. `openPairs()` lists every pair that could go now; the status line shows the count, the hint picks from it, and when it is empty the game is stuck.

The layouts of this game are its own: Temple, Pyramid, Butterfly, Bridge, Fortress, each with 144 tiles, and the small Tea House with 72 for a quick game. A smaller layout gets every face of some randomly chosen kinds four times, so every face still comes in pairs.

## Step 3: A deal that can always be won

Shuffle 144 tiles and lay them out at random, and many deals cannot be won. The simplest case: two matching tiles lie on top of each other, and the third and fourth are already gone. The player cannot see this coming. A good computer game must never deal such a game.

You could deal at random and let a solver check the deal. But solving a deal is hard (it is a search through a huge tree), and you would have to throw many deals away. There is a much simpler way: **play the game backwards**.

Start with an empty table. Take a pair of faces and put the two tiles on two places that would be **free** if they were the only tiles on the table so far. Then the next pair, again on places that are free at that moment, and so on until the table is full. Now play forwards: the last pair laid is free, take it off. Then the pair before it is free again, because the table looks exactly as it did when that pair was laid. Taking the pairs off in the reverse order clears the table. At least one way through exists, guaranteed by construction.

<figure markdown>
![The order in which a small deal was laid](images/mahjong/deal-order.png){ width="420" }
<figcaption>A small layout filled backwards. The red number says when each pair was laid. Taking off 8, then 7, then 6 ... always finds both tiles free.</figcaption>
</figure>

```java title="amade-mahjong-game · domain/Deal.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/domain/Deal.java:deal"
```

`place` tries the open places in random order, lays a tile, and checks with the same `free` method the player's clicks use. A tile may only be laid where something supports it (`supported`): a place on layer 1 must wait until the four quarters under it are filled.

### The trap: a gap in a row

The first version of this deal hung forever on the bigger layouts. The reason is worth understanding. Imagine a row of five places, and the filling puts tiles on places 1 and 3 early. Place 2 now lies between two tiles. When would it be free? Only when 1 or 3 is gone, but in the backwards game tiles are only added, never taken away. Place 2 can never be filled, and the deal runs into a dead end at the very end.

The cure is a rule for the filling: **a row grows only at its ends.** A place may be filled if its row (the places joined side by side, called a *segment*) is still empty, or if it lies right next to a tile already there. Then a gap can never appear. The `open` method in `Deal` applies this rule; with it, the six layouts deal in a few milliseconds. After 200 failed attempts the deal drops the rule; that has not happened in any test, but it keeps the shuffle (Step 7) safe on strange remainders.

### The proof is a test

The guarantee is only as good as the code. The test does what the argument above says: it asks the deal for the order in which it laid the pairs, then takes them off in reverse and expects an empty table, for 25 deals of every layout:

```java title="amade-mahjong-game · test/domain/DealTest.java"
--8<-- "amade-mahjong-game/src/test/java/eu/amadeos/games/mahjong/domain/DealTest.java:test"
```

### Game numbers

`Deal.deal(layout, number)` creates its `Random` from the number. The same number always gives the same deal, so the window can show it ("Game 4711"), *Restart* can deal the same game again, and two players can compete on the same deal. This is the seed idea that part II will turn into a part of the engine ([Snake](22-snake.md#step-4-chance-that-repeats)), used here in its simplest form.

## Step 4: The presenter

The window and the rules are kept apart as in Mines and Solitaire. The presenter talks to the window only through an interface, which the tests replace with a fake:

```java title="amade-mahjong-game · ui/main/MahjongView.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/main/MahjongView.java:view"
```

A click is a small state machine with one state, the selected tile:

```java title="amade-mahjong-game · ui/main/MahjongPresenter.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/main/MahjongPresenter.java:click"
```

Undo works exactly as in Solitaire: before each change the presenter records a copy of the board in the engine's `History`, and undo swaps the current board for the last copy.

```java title="amade-mahjong-game · ui/main/MahjongPresenter.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/main/MahjongPresenter.java:undo"
```

After every change, one method brings the window up to date and decides what the new state means:

```java title="amade-mahjong-game · ui/main/MahjongPresenter.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/main/MahjongPresenter.java:refresh"
```

The clock starts with the first pair, not with the deal, so looking at the building costs nothing. A hint adds 15 seconds to the time and a shuffle 60, so the best times stay fair; the engine's `HighScores` with `Ranking.LOWER_WINS` keeps the ten best times of every layout, as Mines does for its levels.

## Step 5: Chinese characters without a font

The characters and winds show Chinese characters: 一 to 九 for the numbers, 萬 for "ten thousand", 東南西北 for the winds, 中 and 發 for two of the dragons. Java draws text with the fonts of the computer, and the amadeOS image has no font with Chinese characters; on such a computer the tiles would show empty boxes.

The game needs only **16 characters**, so it carries them itself, not as a font but as **outlines**. A small tool, `tools/GlyphExport.java`, opens a free font (Noto Serif CJK, under the SIL Open Font License) once on the developer's computer, asks Java2D for the outline of each character, and writes the path commands into a text file:

```text title="amade-mahjong-game · resources/glyphs.txt (one line, shortened)"
中 M 786 547 L 561 547 L 561 280 L 786 280 L 786 547 Z M 598 47 ...
```

`M` moves, `L` draws a line, `Q` and `C` draw curves, `Z` closes the shape: the same commands as in SVG paths and in Java's `Path2D`. Reading them back is a loop:

```java title="amade-mahjong-game · ui/view/Glyphs.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/view/Glyphs.java:load"
```

A `Path2D` scales without loss, can be filled in any colour and looks the same on every computer. The font's licence travels with the game (`licenses/` in the jar and in the Debian package), because the outlines are derived from the font.

## Step 6: Tiles with depth

### Painting one tile

A tile is drawn from the back to the front: a soft shadow, the green back, an ivory edge showing to the lower right, then the face with a gentle gradient. The face itself is drawn in a design box of 48 × 64 units, scaled to the tile, exactly like the cards in Solitaire:

```java title="amade-mahjong-game · ui/view/TilePainter.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/view/TilePainter.java:tile"
```

### Where a tile lies

`BoardGeometry` turns places into pixels. A place moves half a tile per column and row, and every layer moves up and to the left by the tile's thickness. That small offset is all it takes to make the building look three-dimensional: the eye reads the shifted tile with its visible edge as lying on top.

The order of painting does the rest. The layout sorts its places once: lowest layer first, and within a layer top row first, left to right. Painted in this order, each tile covers the edges of those behind and below it. This is the **painter's algorithm**, the same one Cruise uses for its road.

### What is under the mouse

Tiles overlap on screen, and the mouse must find the one the player sees. Walk the painting order **backwards**: the first tile whose face holds the point is the one painted last, which is the one on top.

```java title="amade-mahjong-game · ui/view/BoardGeometry.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/view/BoardGeometry.java:hit"
```

### Many tiles, few pictures

144 tiles with gradients, outlines and curved characters are a lot of drawing for each frame of an animation. But there are only 42 different faces. So the view draws each face **once** into a picture (a sprite) and copies that picture for every tile:

```java title="amade-mahjong-game · ui/view/BoardView.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/view/BoardView.java:sprites"
```

Two details make this sharp. The sprite is drawn at the **screen scale** (2 on a HiDPI screen), and `blit` undoes that scale while copying, so one pixel of the picture lands on one pixel of the screen. And the cache knows what its pictures depend on: tile size, scale, the corner numbers and the theme colour. When any of them changes, the key changes and the pictures are made again.

### Marks and movement

```java title="amade-mahjong-game · ui/view/BoardView.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/view/BoardView.java:paint"
```

The selected tile gets the theme's accent colour, the hinted pair gold. With *View › Highlight Free Tiles*, the blocked tiles are dimmed, which helps beginners see the rule. A blocked tile that is clicked shakes for a moment: a sine wave that dies down, so the player sees why nothing happened.

As in Solitaire, the view compares the old and the new board and animates the difference, without being told what happened:

```java title="amade-mahjong-game · ui/view/BoardView.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/view/BoardView.java:show"
```

Tiles that left fly together and fade; tiles that arrived (a new deal, an undo, a shuffle) drop in from above, one after another from the bottom layer up, so a new deal builds its building before your eyes. Both use the engine's `Tween` and `Easing` from chapter 11.

## Step 7: Hints, shuffles and the way out

Even a deal that can be won can be lost: the player takes the wrong pair, and later nothing goes any more. Three tools help.

The **hint** shows one of `openPairs()`; pressing *H* again shows the next. The **shuffle** lays the remaining tiles out again, and here the backwards deal pays off a second time: the shuffle collects the faces left, pairs them by group, and fills only the places that still hold tiles, with the same `fill` method as the deal. A shuffled table can therefore always be cleared, too.

```java title="amade-mahjong-game · domain/Deal.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/domain/Deal.java:shuffle"
```

And when `refresh` finds no open pair, the window asks what to do. It waits a moment first, so the player sees the last pair leave, and then offers four ways out:

```java title="amade-mahjong-game · ui/main/MahjongWindow.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/main/MahjongWindow.java:way-out"
```

The answer goes back to the presenter as a `WayOut`, so the presenter test can play a stuck game and check every answer without a dialog on screen.

<figure markdown>
![Highlighting free tiles in the dark theme](images/mahjong/highlight-free.png){ width="600" }
<figcaption>Butterfly in the dark theme with "Highlight Free Tiles": the blocked tiles are dimmed.</figcaption>
</figure>

## Step 8: Choosing a layout

*Game › Layout...* (*Ctrl+L*) opens a dialog with a preview of every layout, its level and number of tiles, the game number and the best time.

<figure markdown>
![The new-game dialog](images/mahjong/new-game.png){ width="520" }
<figcaption>Six layouts, a game number and the best time on the chosen layout.</figcaption>
</figure>

The previews are drawn by the same geometry as the game, only with plain tiles and much smaller. A layout file that is wrong shows up here first, which makes the dialog a handy tool while designing layouts.

## Step 9: The celebration

When the table is clear, every tile of the layout rises once more and flies outwards on a spiral, the top tiles first, turning and fading:

```java title="amade-mahjong-game · ui/view/BoardView.java"
--8<-- "amade-mahjong-game/src/main/java/eu/amadeos/games/mahjong/ui/view/BoardView.java:celebration"
```

Each tile is turned around the middle of the table by an angle that grows with time (a rotation, as in Rocks, here with `cos` and `sin` written out), and its distance grows with `t²`, so the spiral starts slowly and opens wide. The sprites make it cheap: 144 copies of 42 pictures per frame.

## Step 10: What moved into the engine

Nothing, and that is a good sign. Mahjong uses `undo.History`, `anim.Tween` and `Easing`, `swing.Animator`, `time.GameClock`, `score.HighScores` with `swing.HighScoreDialog` and `swing.GameMenus`, all unchanged. The engine of part I was built for games that wait for the player, and a third such game fits into it.

What stays in the game? Layouts, the deal and the tile painter. The backwards deal is the most interesting candidate for the engine, but it is closely tied to the rule of free tiles. If a second game ever builds solvable positions backwards (a sliding puzzle, a matching game on a grid), the general part would move: "fill places in steps, each step must leave the new things removable".

## Exercises

1. **Your own layout.** Write a seventh layout file of 144 tiles (a bridge with towers, your initials). Which errors does `Layout` report when you make a mistake on purpose? Add the layout to `Layout.IDS` and run `DealTest`.
2. **Two at a time.** Change the hint so it shows a pair whose removal frees the most new tiles. Is that always the better move?
3. **Solver.** Write a search that tries to clear a board without the deal's order (depth first, with the pairs sorted by your rule from exercise 2). How long does it take for Temple? What does that tell you about the backwards deal?
4. **Statistics.** Games played and won per layout, and the average time. Where would you store them, and how does a restart count?
5. **Tiles in a new style.** Write a second `TilePainter` with a different look (wood, glass, playing-card symbols for the suits) and an option to switch. Which parts of `BoardView` must know about it?

---

With Mahjong, part I ends. All three games so far waited for the player. In part II the world starts moving by itself: in **Paddle**, a ball flies whether you press a key or not, and we build the game loop that keeps it moving.
