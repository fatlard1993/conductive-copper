# Conductive Copper

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/conductive-copper"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Redstone dust cannot climb. Copper can: copper blocks carry a signal, up a wall as easily as along the floor, and pay for their oxidation in signal strength.

![A lever on the floor beside a column of copper blocks that climbs a stone brick wall and runs along its top to a lit redstone lamp](screenshots/copper-climbs.jpg)

## What to know first

- **What carries**: full blocks, cut, chiseled, grates, cut copper stairs and slabs, bulbs, bars and chains. Waxing does not insulate, it only stops the copper weathering.
- **Each oxidation level costs a signal more**: unoxidized copper is lossless, exposed loses 1 a block, weathered 2 and oxidized 3. Gold carries a signal too, and since it never oxidizes it never loses any: the lossless wire. Iron carries one as well, but it is a poor conductor. Water carries a signal too, as well as what is dissolved in it lets it.
- **Built components.** There are no component blocks to craft. A component is something you build out of blocks that follow the rules: a diode, a fuse and ground, a capacitor, a coil and a transformer, a pressure sensor and a clock, lamps, a galvanic cell, a thermocouple, a thermostat and a quartz gate.
- **Live copper**: a copper line carrying a signal is live, and it does more than light a lamp.
- **Heat**: copper and iron carry heat as well as signal, and cold too.
- With [village-quests](https://github.com/fatlard1993/village-quests) installed, a toolsmith or armorer who trusts you now and then raises a mast in front of you.

## Circuit puzzles

With [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions) installed, `/pvp play conductive_copper:circuit_puzzles` opens a room with a lamp, a door or a bell in it and only a few blocks of copper to wire it with, and a lineworker with hints. Twenty-nine levels, from a first wire to calling down lightning, one more where [Player Detector](https://github.com/fatlard1993/player-detector) is installed and one where [Let's Cook](https://github.com/fatlard1993/lets-cook) is.

## Learn more

- [What carries a signal](docs/conductors.md): every conductor and what it costs a signal, worked examples, slabs and stairs, mixed slabs, Block Tip, and how long a line can run.
- [Learning it](docs/learning.md): why copper climbing is the point, and the mast a villager raises.
- [Built components](docs/components.md): the diode, lightning and fuses, the capacitor, the coil and transformer, induction heating, quartz, lamps, the galvanic cell, the thermocouple, the thermostat and the quartz gate.
- [Miniatures](docs/miniatures.md): circuits built inside a [Minicraft](https://github.com/fatlard1993/minicraft) miniature, and the prebuilt parts and their recipes.
- [Live copper](docs/live-copper.md): shocks, frogs, bees, lightning, bubble columns and static.
- [Heat](docs/heat.md): what warms and chills metal, and what warm, hot and cold metal do.
- [Circuit puzzles](docs/circuit-puzzles.md): the levels, what each teaches, and the lineworker's hints.

## For server owners

### Village Quests standing

A toolsmith or armorer raises a mast from 15 standing with their village, early in what Village Quests calls Trusted.

### Installing

Server-side, with [Fabric API](https://modrinth.com/mod/fabric-api) and [Pandorical](https://github.com/fatlard1993/pandorical) beside it. [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions), where installed, plays the circuit puzzles. Each client needs Pandorical, for the gold and iron slabs and carbonized bamboo, but not this mod. Singleplayer works too.

### Development

Installing and building are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
