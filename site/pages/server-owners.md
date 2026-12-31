# Running it on a server

## Putting it in

<!-- README: Installing -->

[Get it on ender index](https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/conductive-copper), where every release says which Minecraft version it is for. [Pandorical](https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/pandorical) is there too. Put them in the server's `mods` folder with Fabric API and start it.

The mod has no config file and no commands of its own. The circuit puzzles have [one setting](../../docs/circuit-puzzles.md#settings).

## What changes in a world that already has copper

Copper that was only decoration carries a signal as soon as the mod is in. Look over these before you add it to a world people have built in:

- **Copper touching redstone.** A copper roof, floor or pipe that a lever, button or repeater powers now powers what it touches.
- **Quartz floors.** Plain quartz and amethyst blocks give copper beside them a pulse when stepped on.
- **Lightning rods on copper roofs.** A strike with no way to earth heats the line it hits for twenty seconds, and wool or carpet touching it can catch fire. A line down to [mud or still water](../../docs/components.md#fuse-and-ground) takes it safely.
- **Thunderstorms.** Players out in the rain in metal armour are struck more often. A lightning rod in range still takes the strike.

## What works with it

| Beside it | What it adds |
|---|---|
| [PvP Dimensions](https://fatlard1993.github.io/pvp-dimensions/) | the [circuit puzzles](../../docs/circuit-puzzles.md), and a demo of the mod with a kit of copper, levers and lamps |
| [Player Detector](https://github.com/fatlard1993/player-detector) | one more puzzle |
| [Let's Cook](https://github.com/fatlard1993/lets-cook) | one more puzzle, and ice boxes that [cold metal keeps cold](../../docs/heat.md) |
| [Minicraft](https://fatlard1993.github.io/minicraft/) | circuits inside [miniatures](../../docs/miniatures.md), and eighteen parts to craft |
| [Block Tip](https://github.com/fatlard1993/block-tip) | what any conductor is carrying, on looking at it |
| [Mixed Slabs](https://github.com/fatlard1993/mixed-slabs) | copper, gold and iron slabs that still conduct with another slab on top |
| [Village Quests](https://github.com/fatlard1993/village-quests) | [the mast](../../docs/learning.md), a quest from a toolsmith or an armorer |

None of them is needed.

## Village Quests standing

<!-- README: Village Quests standing -->
