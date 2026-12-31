# What carries a signal

The copper that carries: full blocks, cut, chiseled, grates, cut copper stairs and slabs, bulbs, bars and chains. Doors and trapdoors do not, and a lightning rod carries only one way, as a diode (see [Built components](components.md#diode)). Waxing does not insulate, it only stops the copper weathering. Gold carries a signal too, and since it never oxidizes it never loses any: the lossless wire.

Iron carries one as well, but it is a poor conductor and costs as much as fully oxidized copper: iron bars, iron chains and plain rails, good for a short link and no further. Powered, detector and activator rails stay redstone components, reading the line rather than carrying it.

Gold and iron slabs, cut from their blocks at a crafting table or a stonecutter, run a lossless or a cheap line under a floor the way cut copper slabs do.

Water carries a signal too, as well as what is dissolved in it lets it. Fresh water loses four strength a block and crosses three; the ocean's salt water loses three and crosses four; water touching potent sulfur is an acid, losing two and crossing seven. Flowing water is the poorest, losing five a block, but that is enough to close a gap it floods into: two copper blocks with a gap between them make a leak alarm. Ice carries nothing, so melting it closes a circuit. Copper holding water, such as a waterlogged slab, grate or stair, costs what its copper costs and conducts through its water too: a waterlogged bottom slab carries a signal up into the block above it, where a dry one would not. Water held by anything else, such as a waterlogged stone stair, carries nothing.

A block a lever, button or repeater powers passes that on to copper beside it, as it would to dust, and a signal takes the route through copper and gold that costs it least. A copper bulb toggles when a signal arrives, and shows itself powered while it has one.

## Resistance values

| Oxidation level | Resistance per block |
|-----------------|---------------------|
| Unoxidized | 0 (lossless) |
| Exposed | 1 |
| Weathered | 2 |
| Oxidized | 3 |
| Gold block or slab | 0 (never changes) |
| Iron bars, chains, rails and slabs | 3 (never changes) |
| Water touching potent sulfur | 2 |
| Ocean water | 3 |
| Fresh water | 4 |
| Flowing water | 5 |
| Block of coal | 2 (never changes, but burns) |
| Carbonized bamboo | 2 (a filament when sealed in glass) |
| Wet sponge | 4 |
| Mud | 5 |
| Clay | 6 |

![Four rows of copper on a dark wall, each with a lamp over every block and a block of redstone at its left end. The new copper lights all sixteen of its lamps, the exposed fourteen, the weathered seven and the oxidized four](../screenshots/how-far-copper-carries.jpg)

A dry sponge carries nothing, so drying a wet one in a furnace or the Nether resets a water switch. Mud dried into clay carries less, and fired into terracotta nothing. Mud and clay are bounded like water: a line beside a swamp does not wander through all of it.

## Examples

Starting with a lever (power level 15):
- **15 unoxidized copper blocks** → Signal strength 15
- **10 exposed copper blocks** → Signal strength 5 (15 - 10×1)
- **5 weathered copper blocks** → Signal strength 5 (15 - 5×2)
- **5 oxidized copper blocks** → Signal strength 0 (15 - 5×3 = 0)

Mix oxidation levels to set how far a signal reaches. Copper, gold, iron and water join freely in one line.

Slabs and stairs conduct only through the faces their copper touches. A bottom slab carries a signal down and sideways but not up into the block above it, and a bottom slab beside a top slab does not connect at all; stairs join each other only where their copper meets.

With [mixed-slabs](https://github.com/fatlard1993/mixed-slabs) installed, a cut copper, gold or iron slab built into a mixed slab still conducts. One copper half is enough; with two, the signal takes the cleaner one, so the block costs what its least oxidized half costs. Copper under stone carries a signal down and sideways, never up through the stone. A lever, button or pressure plate built onto a copper slab powers the copper under it.

With [block-tip](https://github.com/fatlard1993/block-tip) installed, looking at any conductor shows the strength it is carrying right now, and what it costs a signal crossing it where the card has room for both.

## Limits

A copper line of more than **256 blocks** still carries, but its far end may get less signal than it should.
