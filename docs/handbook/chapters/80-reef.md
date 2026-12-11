# 80. Reef

**Reef** is a shooting game from the early arcades, moved under water. A small diving sub moves about the sea floor at the bottom of the screen and fires up into a reef of coral knobs. From the surface a **sea serpent** winds down through the reef, row by row: it swims along until a coral or the edge is in its way, then one row down and back the other way. Every segment you hit becomes a coral where it was, and the serpent **splits** there: the front swims on, and what was behind it becomes a serpent of its own with a new head. A crab scuttles over the sea floor, a jellyfish sinks and leaves corals behind, a ray turns corals into stinging anemones that send the serpent straight down.

<figure markdown>
![The title screen, where a serpent winds through the reef by itself](images/reef/title.png){ width="300" }
![The second wave in the sunlit shallows: two serpents, a crab and the sub](images/reef/play.png){ width="300" }
![The same reef at night](images/reef/night.png){ width="300" }
<figcaption>The title screen (left), the second wave in the Horizon light look (middle), and the night reef of the dark look (right). A head was just hit: 150 points.</figcaption>
</figure>

Reef opens **Part VIII**, *More Action*: games of the kind of Part II, written after the engine manual. They use the engine as it is and add only what they need. For Reef that is one class, a **chain**: segments that glide over a grid one behind the other and can be cut in two anywhere.

The game starts where [Snake](22-snake.md) left off. Snake's body was a queue of cells that jumped one cell per tick. The serpent of Reef is also a line of cells on a grid, but it glides smoothly, it is steered by rules rather than by keys, and the player's shots cut it apart. Read Snake and [Maze](25-maze.md) first; this chapter uses the `Walker` of Maze and the events, sprites, particles and mixer of Part II without explaining them again.

!!! abstract "What you will learn"
    - A **chain**: a head that walks from centre to centre, a body that follows its trail, positions between two centres
    - **Splitting** a chain where it is hit, so both halves go on swimming
    - A **steering** that winds a serpent down through obstacles and back up over the sea floor
    - **Fast shots** that look along their way, so nothing slips between two steps
    - **Creatures** that change the field: one eats corals, one leaves them, one makes them dangerous
    - A **pulse** in the background that gets faster the deeper the serpent swims
    - **Two ways to steer**: keys and gamepad, or the sub following the mouse pointer

The complete game is in [amade-reef-game](https://github.com/amadeos-eu/amade-reef-game).

## The rules

1. The reef is a grid of 28 × 31 cells. The lowest six rows are the **sea floor**; the sub moves only there, in all four directions, and not through corals.
2. The sub fires one shot at a time straight up. A shot hits the first thing in its way.
3. A **coral** takes four hits and gives 2 points when it breaks.
4. A **serpent** comes in at the top, twelve segments long. A segment gives 20 points, a head 150. Each hit segment becomes a coral, and the serpent splits there.
5. Once a serpent's head has reached the sea floor, it winds up and down there, and every few seconds a single head swims in from the side.
6. The **crab** zigzags over the sea floor and eats the corals it crosses: 750, 500 or 250 points, the closer to the sub, the more. The **jellyfish** sinks straight down and leaves corals on the way; it takes two hits and gives 300. The **ray** glides across the middle and turns the corals it touches into **stinging anemones**; a serpent that touches one dives straight to the bottom. The ray gives 800.
7. Now and then a **pearl clam** lies on the sea floor. Shot, it gives 100 points and a double shot for ten seconds.
8. A segment, a crab or a jellyfish that touches the sub takes it. The reef then heals: damaged corals grow back, anemones become corals again, 5 points each, and the serpents that are left come in at the top again.
9. A wave is over when no segment is left. The next serpent is one segment shorter, with one more single head beside it, and a little faster.
10. Every 15,000 points bring another sub, at most six. Easy, Normal and Hard differ in pace, subs and how soon the ray comes, and keep their own best scores.

## Step 1: The reef in cells

As in Snake and Maze, the rules count in cells, and only the painter turns them into logical units. A cell is 12 units, the field 336 × 400 units with a band of 28 at the top for the score. Unlike Snake, positions are not whole numbers: the centre of the cell in column 3, row 5 is (3, 5), and a segment halfway to the right of it is at (3.5, 5), the same as for Maze's walkers.

```java title="amade-reef-game · domain/Field.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Field.java:field"
```

All the numbers of the game sit in the same class, so the balance can be changed in one place:

```java title="amade-reef-game · domain/Field.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Field.java:numbers"
```

```java title="amade-reef-game · domain/Field.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Field.java:points"
```

The reef itself is a grid of numbers: 0 for open water, 1 to 4 for a coral and the hits it can still take, and a second grid of flags for the stinging ones. `Reef.scattered` fills it from the game's `SeededRandom` (chapter 22), so a test can play the same reef twice.

## Step 2: A chain of segments

Snake's body was a `Deque<Cell>`: a new head in front, the tail gone at the back, once per tick. That is fine for a game that moves in jumps. The serpent of Reef should glide, eight cells a second, drawn between the steps, and it should turn only at the centre of a cell, never cutting a corner.

Maze solved half of this with the `Walker`: it walks from centre to centre and asks a `Steering` at every centre which way to go on. A serpent is a walker with a body behind it. So the engine gets a new class, `tile.Chain`. Its head walks like a walker; while the head moves from its cell into the next, every other segment moves from its own cell into the cell of the segment in front of it. When the head arrives, all segments have moved up by one cell, and the queue of Snake turns once: a new cell in front, the last one gone.

```java title="amade-game-engine · tile/Chain.java"
--8<-- "amade-game-engine/src/main/java/eu/amadeos/gameengine/tile/Chain.java:chain"
```

Three things are worth a closer look.

**One progress for all.** All segments are the same part of the way to their next cell, `progress`, between 0 and 1. So `x(i)` and `y(i)` are cheap: the cell of segment `i`, moved `progress` of the way towards its target, which is the cell of segment `i - 1`, or for the head the next cell in its heading. Because every segment only ever walks into the cell the segment in front of it is leaving, the body never takes a shortcut and two segments never share a cell.

**A distance, not a tick.** `advance` takes a distance in cells, like `Walker.walk`, and may pass several centres in one call. That keeps the chain free of clocks: the game decides the speed, and a test can move a serpent exactly three cells with `advance(3, …)`.

**The steering decides.** The chain does not know the reef. At each centre it asks the same kind of `Walker.Steering` that Maze's ghosts use, with the head's cell and the way of its last step. A steering that returns `null` stops the chain.

A test shows the trail:

```java title="amade-game-engine · test/tile/ChainTest.java"
--8<-- "amade-game-engine/src/test/java/eu/amadeos/gameengine/tile/ChainTest.java:test-chain"
```

## Step 3: Cut in two

What makes this kind of game is the split. A shot hits the fifth of twelve segments: the four in front swim on as they were, the fifth is gone, and the seven behind are a serpent of their own whose first segment is now a head, with its own mind.

```java title="amade-game-engine · tile/Chain.java"
--8<-- "amade-game-engine/src/main/java/eu/amadeos/gameengine/tile/Chain.java:split"
```

The front keeps everything: its heading, its progress, its last step. It does not notice that it lost its tail. The back is a new chain standing at the centres of its cells, so its head asks its steering at once. As its last step, it gets the way into the lost segment's cell. That is where it was going, and a steering that turns on obstacles will find a coral there in a moment, because the lost segment turns into one.

```java title="amade-game-engine · test/tile/ChainTest.java"
--8<-- "amade-game-engine/src/test/java/eu/amadeos/gameengine/tile/ChainTest.java:test-split"
```

!!! note "Why the back stops at the centres"
    The back segments were part of the way to the cells in front of them. Letting them finish that way would move the new head into the lost segment's cell, where the coral grows. Standing them at the centres of the cells they were leaving costs a jump of less than a cell, which nobody sees in the burst of bubbles of the hit.

The serpent of the game wraps a chain and passes the split on:

```java title="amade-reef-game · domain/Serpent.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Serpent.java:split"
```

## Step 4: Winding down through the reef

How a serpent swims is its steering. It has two directions in mind: `across`, right or left along the row, and `down`, which way it goes when it has to change rows.

```java title="amade-reef-game · domain/Serpent.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Serpent.java:steer"
```

Read it from the top. A head still above the field swims down into it. A diving serpent goes down until the lowest row. Otherwise it goes on along its row if the next cell is free, or one row down (or up) and turns round. On the lowest row `down` flips, so the serpent winds back up, but only to the top of the sea floor: once a serpent is down there, it stays near the sub.

The last check guards the neck. A serpent that has just stepped up and finds a coral in its way must not be sent down again, straight into its own body; it goes along the row the new way instead. `Chain.advance` trusts its steering on this point, so the steering has to be right, and a test that lets a serpent swim 400 cells along the sea floor makes sure it is.

```java title="amade-reef-game · test/domain/SerpentTest.java"
--8<-- "amade-reef-game/src/test/java/eu/amadeos/games/reef/domain/SerpentTest.java:test-turn"
```

```java title="amade-reef-game · test/domain/SerpentTest.java"
--8<-- "amade-reef-game/src/test/java/eu/amadeos/games/reef/domain/SerpentTest.java:test-dive"
```

## Step 5: The game step

`Game` is plain Java without a clock, like every game since Paddle. `update` takes the time of one step and what the player wants, and the `events` say what happened:

```java title="amade-reef-game · domain/Game.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Game.java:update"
```

```java title="amade-reef-game · domain/Event.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Event.java:event"
```

The serpents swim a distance that grows with the wave and the difficulty. Once a head is on the sea floor, a single head swims in from the side now and then, so a player who waits down there gets no rest:

```java title="amade-reef-game · domain/Game.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Game.java:swim"
```

A wave is one serpent and some single heads, all coming in at the top, the serpent's body still above the field (`Chain.line` with the tail upwards):

```java title="amade-reef-game · domain/Game.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Game.java:wave"
```

## Step 6: Shots that do not miss

A shot flies 48 cells a second, 0.4 cells per step. A segment is hit within 0.55 cells of its centre, so a shot that only looked where it ended each step would mostly hit, but not always: a serpent's segment moving sideways can pass through the gap. Bricks solved this for a ball with a swept test (chapter 21). Here a simpler way is enough, because the shot flies straight up: it looks along the way it went, a quarter of a cell at a time, and hits the first thing it finds.

```java title="amade-reef-game · domain/Game.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Game.java:shots"
```

`hitAt` asks in order: a creature, a segment (`Chain.segmentNear`), the clam, a coral. A hit segment becomes a coral where it is **drawn**, which is not always its own cell: half way to the next cell, `Chain.nearest` gives the next one. A coral right beside the sub would trap it, so none grows there.

```java title="amade-reef-game · domain/Game.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Game.java:hit"
```

```java title="amade-reef-game · test/domain/GameTest.java"
--8<-- "amade-reef-game/src/test/java/eu/amadeos/games/reef/domain/GameTest.java:test-split"
```

## Step 7: The sub

The sub moves on the sea floor and does not swim through corals. It moves along each axis on its own: pushing diagonally into a coral still lets it slide along it, the way the hero of Jump moves one axis at a time (chapter 27). A steering either holds the keys (−1, 0 or +1 per axis) or a point to swim towards, the mouse pointer in cells:

```java title="amade-reef-game · domain/Sub.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Sub.java:move"
```

`SUB_MARGIN` keeps the whole sub on the screen at the edges, although its centre could go to the edge column's centre.

## Step 8: The creatures

Each creature changes the reef in its own way, and that is the point of them: the crab clears the sea floor, the jellyfish fills it again, the ray makes the upper reef dangerous.

```java title="amade-reef-game · domain/Game.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Game.java:roam"
```

Each kind waits its own time before it comes, one of a kind at a time, shorter on Hard (`difficulty.calm`). A jellyfish only comes from the second wave on, and only while fewer than five corals are left on the sea floor, so it fills an empty floor instead of burying a full one.

```java title="amade-reef-game · test/domain/GameTest.java"
--8<-- "amade-reef-game/src/test/java/eu/amadeos/games/reef/domain/GameTest.java:test-creatures"
```

## Step 9: A lost sub

When the sub is lost, everything stops for two seconds. Then the reef heals, and the serpents that are left start again from the top, each as long as it was:

```java title="amade-reef-game · domain/Game.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/domain/Game.java:respawn"
```

```java title="amade-reef-game · test/domain/GameTest.java"
--8<-- "amade-reef-game/src/test/java/eu/amadeos/games/reef/domain/GameTest.java:test-lost"
```

## Step 10: Drawing the reef

Everything is drawn once into sprites (chapter 21) and then only placed. There are four palettes, one per wave in turn, each with its own coral and serpent colours, and a coral has a picture for every strength, so the knob gets smaller with every hit:

<figure markdown>
![Head, segment, sub, crab, jellyfish, ray, coral, anemone and pearl clam, light and dark](images/reef/figures.png){ width="720" }
<figcaption>All figures of the game in the light and the dark look. In the dark look, things glow.</figcaption>
</figure>

```java title="amade-reef-game · ui/game/ReefPainter.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/ReefPainter.java:sprites"
```

```java title="amade-reef-game · ui/game/Figures.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/Figures.java:coral"
```

```java title="amade-reef-game · ui/game/Figures.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/Figures.java:segment"
```

The water, with its light rays by day and its floating plankton by night, is one opaque sprite the size of the field: a gradient, a few transparent shapes and a hundred dots would be too much to draw sixty times a second, but cost nothing once they are a picture.

```java title="amade-reef-game · ui/game/ReefPainter.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/ReefPainter.java:water"
```

The painter then draws from the back to the front: water, corals, the clam, the serpents tail first (so a head lies on its neck), the creatures, the shots, the sub, the particles. The serpents need no interpolation between steps: `Chain.x` and `y` already give a position part of the way, and at 120 steps a second, a frame is never far from a step. Creatures and the sub keep their previous positions and are placed `alpha` of the way, as in Paddle.

```java title="amade-reef-game · ui/game/ReefPainter.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/ReefPainter.java:paint"
```

The score band shows the points, a small sub for each one waiting, the best score and the wave:

```java title="amade-reef-game · ui/game/Hud.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/Hud.java:hud"
```

## Step 11: Sounds and a pulse

All sounds are made from tones, as in Paddle and Swarm: a rising bubble for a shot, a pop for a segment, a crunch for a coral.

```java title="amade-reef-game · ui/game/SoundBank.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/SoundBank.java:sounds"
```

The events become bursts of bubbles, flying numbers and sounds in one `switch` over the sealed `Event` interface, so the compiler reminds us when an event has no answer:

```java title="amade-reef-game · ui/game/Effects.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/Effects.java:react"
```

Under the game runs a low **pulse**, the mixer's drone (chapter 48) playing one beat over and over. Its rate follows the deepest head: slow while the serpents are near the surface, almost three beats a second when one reaches the sea floor. The player hears the danger before looking.

```java title="amade-reef-game · ui/game/Effects.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/Effects.java:pulse"
```

## Step 12: Keys, gamepad and mouse

The controls are bound as in Blast (chapter 26): arrow keys or WASD, Space or Ctrl to fire, and every gamepad steers the one sub.

```java title="amade-reef-game · ui/game/ReefGame.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/ReefGame.java:controls"
```

The mouse is the third way. Once it moves over the field, the sub swims towards the pointer, at its normal speed and around corals, until a key moves it again. The pointer is turned from logical units into cells, and the left button fires:

```java title="amade-reef-game · ui/game/ReefGame.java"
--8<-- "amade-reef-game/src/main/java/eu/amadeos/games/reef/ui/game/ReefGame.java:play"
```

```java title="amade-reef-game · test/ui/game/ReefGameTest.java"
--8<-- "amade-reef-game/src/test/java/eu/amadeos/games/reef/ui/game/ReefGameTest.java:test-mouse"
```

The window around the game is the one of the other action games: *Game → New*, *Pause*, the difficulty as radio buttons, *High Scores*, full screen with F11, the frame times with F12, sound and graphics settings, and the five languages.

## What moved into the engine

| From Reef | Engine package | Why |
|---|---|---|
| A chain of segments that follows its head over a grid, glides between centres and splits where hit | `eu.amadeos.gameengine.tile.Chain` | Serpents, worms, trains of wagons, a snake that glides; anything that moves as a line on a grid |

What stays in the game: the field and its numbers, the reef, the serpent's steering, the sub, the shots, the creatures and the clam, the waves, the painter and its figures, the sounds, the pulse and the scenes.

## Exercises

1. **A gliding snake.** Rewrite the snake of chapter 22 with a `Chain`: the keys become its steering, and an apple adds a segment at the tail. What does `Chain` need for growing, and why is the tail's cell the right place for the new segment?
2. **Poisoned corals.** In some games of this kind, a segment that hits a coral which glows dives straight down too. Add a second kind of creature that makes corals glow, and let the steering tell glowing from stinging. Which test do you write first?
3. **Two players.** Add a second sub, steered by WASD while the first uses the arrows. Who gets the points of a coral both have hit?
4. **A tougher head.** Let a head take two hits from wave five on, flashing after the first. Where does the count belong, in the serpent or in the chain?
5. **The reef as a level.** Instead of scattering corals, read the start of each wave from a text file, as Bricks reads its levels. How do you make sure the sub's start is free?

---

Reef opens **Part VIII**, *More Action*. What the next games of this part add to the engine will be told in their chapters, and, as always, in Part IV and the [glossary](appendix-glossary.md).
