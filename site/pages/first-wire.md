# Your first wire

A lever, a few blocks of copper and a redstone lamp. Nothing is crafted, and no block is a special one: it is the copper you already have.

## Up a wall

![A lever on the floor beside a column of copper blocks that climbs a stone brick wall and runs along its top to a lit redstone lamp](../../screenshots/copper-climbs.jpg)

1. Put a lever on the floor.
2. Put a block of copper beside it, and stack more on top, up the wall.
3. Turn along the top of the wall, block against block.
4. Put a redstone lamp at the end, touching the copper.
5. Pull the lever.

The lamp lights. Blocks have to touch side to side: two that meet only at an edge are not joined. The line can turn, climb, drop and split as you like, and new copper brings the lamp the whole 15 however long the way is, up to [256 blocks](../../docs/conductors.md#limits).

Anything that takes redstone can go at the end: a door, a piston, a bell, or dust to carry on with.

## When the lamp stays dark

![Two copper masts five blocks high, each with a lever at the bottom switched on and a lamp on top. The left one is green all the way up and its lamp is dark. The right one has a single block scraped a stage cleaner, and its lamp is lit](../../screenshots/the-dark-mast.jpg)

Look at the colour of the copper. A lever gives 15, and oxidized copper takes 3 a block, so five green blocks eat all of it. The mast on the right is the same but for one block, scraped once with an axe. That leaves the lamp 1, and 1 is enough.

| Copper | Costs a block | How far 15 goes |
|---|---|---|
| New | 0 | as far as the line does |
| Exposed | 1 | 14 blocks |
| Weathered | 2 | 7 blocks |
| Oxidized | 3 | 4 blocks |

- **Scrape it** with an axe to take it back a stage.
- **Wax it** with honeycomb so it stays as it is. Wax does not insulate.
- **Go round it.** A signal takes the cheapest way through, so a clean line beside a green one is used by itself.

With [Block Tip](https://github.com/fatlard1993/block-tip) installed, look at any block in the line to see what it carries now. Walk along the line and watch the number fall to find the block that eats it.

![A weathered copper block between an exposed one and another weathered one, seen up close, with a card at the top of the screen reading Waxed Weathered Copper and 11/15](../../screenshots/block-tip-on-a-line.jpg)

## What the other metals do

![Three rows on a dark wall, each with a lamp over every block and a block of redstone at its left end. The gold lights all sixteen of its lamps, the coal seven and the iron bars four](../../screenshots/gold-coal-and-iron.jpg)

- **Gold** never weathers and never loses anything. It is the wire for a long line outdoors.
- **Coal**, a whole block of it, costs 2 and always will. Use it to weaken a signal on purpose. It burns if the metal beside it gets hot.
- **Iron** costs 3: bars, chains, plain rails and iron slabs. It is good for a short link. A block of iron carries no signal at all, only [heat](../../docs/heat.md).

## Across water

![Two pools four blocks across, each with a lever switched on at its left side and a lamp at its right. The plain water on the left leaves its lamp dark. Yellow sulfur bubbles out of the water on the right and its lamp is lit](../../screenshots/sulfur-water.jpg)

Water carries a signal, badly. Plain water costs 4 a block, so a lever's signal crosses three blocks of it and no more. With potent sulfur touching it the water costs 2, and the same lever crosses seven. Both pools here are four across.

That is also a leak alarm: leave a gap in a line, and the lamp comes on when water runs into it.

## Keep two lines apart

Copper joins any copper it touches. To run two lines past each other, leave a block between them, or make one of them pass inside a [miniature](../../docs/miniatures.md) if your server has Minicraft.

## What next

- [Every component](every-component.md): what to build when a wire is not enough.
- [What carries a signal](../../docs/conductors.md): slabs, stairs, mud, sponges and all the numbers.
- [Circuit puzzles](../../docs/circuit-puzzles.md): the same lessons as a game.
