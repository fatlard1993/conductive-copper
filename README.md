# Conductive Copper

A Minecraft Fabric mod that makes copper and gold blocks conduct redstone signals.

## Features

- **Copper blocks conduct redstone** - Full blocks, cut, chiseled, grates, cut copper stairs and slabs, and bulbs; doors, trapdoors, bars, chains and lightning rods do not
- **Both waxed and unwaxed copper** - Waxing doesn't insulate, it just prevents oxidation
- **Gold conducts too** - Never oxidizes, never loses signal: the lossless wire
- **Oxidation-based resistance** - More oxidized copper = more signal loss
- **Copper bulbs work naturally** - Toggle on rising edge, show powered state when receiving power
- **Powered blocks feed it** - A block a lever, button or repeater powers passes that on to copper beside it, as it would to dust
- **Optimal path finding** - Signals take the lowest-resistance route through copper networks

## Learning It

Copper carrying redstone sideways is a curiosity: dust already does that, and cheaper. Copper carrying it **upward** is the point, because dust cannot climb at all and the vanilla answer is a staircase of repeaters taking up a room.

So with [village-quests](https://github.com/fatlard1993/village-quests) installed, a toolsmith or armorer who knows you well enough (reputation 15 or more) now and then raises a mast in front of you: switch at the bottom, lamp at the top, nothing between them but copper. They throw the lever and nothing happens.

Five oxidized blocks eat exactly the fifteen a lever makes, so the signal arrives at zero. Dark, not dim: dim reads as nearly working, dark reads as broken, and broken is the question worth asking. Scraping one block with an axe moves a number that was not moving.

The mast stays up afterwards. It works now.

## Resistance Values

| Oxidation Level | Resistance per Block |
|-----------------|---------------------|
| Unoxidized | 0 (lossless) |
| Exposed | 1 |
| Weathered | 2 |
| Oxidized | 3 |
| Gold block | 0 (never changes) |

## Examples

Starting with a lever (power level 15):
- **15 unoxidized copper blocks** → Signal strength 15
- **10 exposed copper blocks** → Signal strength 5 (15 - 10×1)
- **5 weathered copper blocks** → Signal strength 5 (15 - 5×2)
- **5 oxidized copper blocks** → Signal strength 0 (15 - 5×3 = 0)

Mix different oxidation levels to control signal decay. The mod automatically finds the lowest-resistance path through your network, and gold and copper join freely.

Slabs and stairs conduct only through the faces their copper touches. A bottom slab carries a signal down and sideways but not up into the block above it, and a bottom slab beside a top slab does not connect at all; stairs join each other only where their copper meets.

With [mixed-slabs](https://github.com/fatlard1993/mixed-slabs) installed, a cut copper slab built into a mixed slab still conducts. One copper half is enough; with two, the signal takes the cleaner one, so the block costs what its least oxidized half costs. Copper under stone carries a signal down and sideways, never up through the stone. A lever, button or pressure plate built onto a copper slab powers the copper under it.

With [block-tip](https://github.com/fatlard1993/block-tip) installed, looking at any conductor shows the strength it is carrying right now, first, then what it costs a signal crossing it.

## Limits

Copper networks are limited to **256 blocks**. Larger networks will still conduct, but pathfinding stops exploring beyond this limit, which may result in lower signal strength at the edges.

## Installing

Server-side only, and Pandorical is not needed: players connect with an unmodified client. Singleplayer works too.

## Development

Installing and building are in [DEVELOPMENT.md](DEVELOPMENT.md).

## License

MIT, see [LICENSE](LICENSE).
