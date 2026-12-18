# Conductive Copper

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/conductive-copper"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Redstone dust cannot climb. Copper can: copper blocks carry a signal, up a wall as easily as along the floor, and pay for their oxidation in signal strength.

![A lever on the floor beside a column of copper blocks that climbs a stone brick wall and runs along its top to a lit redstone lamp](screenshots/copper-climbs.jpg)

The copper that carries: full blocks, cut, chiseled, grates, cut copper stairs and slabs, bulbs, bars and chains. Doors and trapdoors do not, and a lightning rod carries only one way, as a diode (see Built components). Waxing does not insulate, it only stops the copper weathering. Gold carries a signal too, and since it never oxidizes it never loses any: the lossless wire.

Iron carries one as well, but it is a poor conductor and costs as much as fully oxidized copper: iron bars, iron chains and plain rails, good for a short link and no further. Powered, detector and activator rails stay redstone components, reading the line rather than carrying it.

Gold and iron slabs, cut from their blocks at a crafting table or a stonecutter, run a lossless or a cheap line under a floor the way cut copper slabs do.

Water carries a signal too, as well as what is dissolved in it lets it. Fresh water loses four strength a block and crosses three; the ocean's salt water loses three and crosses four; water touching potent sulfur is an acid, losing two and crossing seven. Flowing water is the poorest, losing five a block, but that is enough to close a gap it floods into: two copper blocks with a gap between them make a leak alarm. Ice carries nothing, so melting it closes a circuit. Copper holding water, such as a waterlogged slab, grate or stair, costs what its copper costs and conducts through its water too: a waterlogged bottom slab carries a signal up into the block above it, where a dry one would not. Water held by anything else, such as a waterlogged stone stair, carries nothing.

A block a lever, button or repeater powers passes that on to copper beside it, as it would to dust, and a signal takes the route through copper and gold that costs it least. A copper bulb toggles when a signal arrives, and shows itself powered while it has one.

## Learning it

Copper carrying redstone sideways is a curiosity: dust already does that, and cheaper. Copper carrying it **upward** is the point, because dust cannot climb at all and the vanilla answer is a staircase of repeaters taking up a room.

So with [village-quests](https://github.com/fatlard1993/village-quests) installed, a toolsmith or armorer who trusts you now and then raises a mast in front of you: switch at the bottom, lamp at the top, nothing between them but copper. They throw the lever and nothing happens.

Five oxidized blocks eat exactly the fifteen a lever makes, so the signal arrives at zero. Dark, not dim: dim reads as nearly working, dark reads as broken, and broken is the question worth asking. Scraping one block with an axe moves a number that was not moving.

The mast stays up afterwards. It works now.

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

With [block-tip](https://github.com/fatlard1993/block-tip) installed, looking at any conductor shows the strength it is carrying right now, first, then what it costs a signal crossing it.

## Built components

There are no component blocks to craft. A component is something you build out of blocks that follow the rules above; with [Minicraft](https://github.com/fatlard1993/minicraft), a miniature built the same way is one too, and some come crafted ready-made (see Miniatures).

**Diode.** A lightning rod laid in a copper run touches the line only at its two ends, and passes a signal one way only: in at the end it stands on, out at the end it points to. Fed from the tip, it carries nothing back. Weathering costs it what it costs any copper, and it is still a lightning rod.

**Fuse and ground.** Lightning striking a rod joined to a copper line sends a surge through all of it, diodes or not, and the line decides where it goes, the first of these it can:

- **Grounded**, with still water in the line or mud touching it: into the earth, harming nothing.
- **Gapped**, with one block of air between the line and mud, still water, or another line that is grounded: a spark gap. No signal crosses air, so the gap leaves your circuit alone, but a surge jumps it with a crackle and goes to ground. Two blocks of air are too far.
- **Fused**, with an iron chain in the line: iron is the weak point, so every chain in the line blows, and the line stays open until you hang a new one.
- **Neither**: it arcs. Anything standing on the line near the rod is shocked, and carpet laid over the copper may catch fire. The line is overloaded: every block of its metal is hot for twenty seconds, hot enough to burn feet, and wool or carpet touching it smoulders and catches. A fuse that blows spares the line this, which is what a fuse is for.

Mud in the line itself grounds it as well as mud beside it. A rod on the roof wants a line down to mud or water, as a real lightning conductor wants its earth.

**Capacitor.** Two parallel plates of full copper blocks, one block apart, with a layer between them that does not conduct. What the layer is decides how much it holds:

| Between the plates | Holds, per block |
|--------------------|------------------|
| Wool | 1 |
| Glass | 2 |
| Terracotta | 4 |
| Glazed terracotta | 8 |

Bigger plates hold more, one block of filling at a time. Air holds nothing, so two copper lines laid a block apart, a common compact layout, stay two plain lines.

Feed either plate and the capacitor charges toward the feed's strength, fast at first and then slower; the more it holds, and the more its plates have weathered, the longer it takes. Both plates give their lines its charge, so when the feed goes the lines stay live while the charge lasts: a lamp that fades out instead of snapping off, or a delay measured in blocks of terracotta. A comparator reading a plate reads the charge, 0 to 15. It leaks slowly, four times as fast in rain or with water touching it, and a line to ground, mud or still water, empties it at once. Block Tip shows the charge and what it holds.

Join a charged capacitor's plates, with copper or with lines that meet, and it empties at once as a surge through whatever joins them: grounded, it goes to earth; from half charge up it blows any iron chain in the way; with neither, it arcs, more weakly the less it held, and only from 12 up does it leave the line hot enough to burn. A capacitor whose plates are joined holds nothing, since one line feeding both gives no difference across it. An arc touching an oxidized copper golem statue scrapes a stage of oxidation off it, one jolt at a time: a defibrillator.

**Coil.** Ring an iron block with copper on all four sides, corners or not, and it becomes a coil, which resists change. A signal reaching the ring from outside builds up in it over a second or two rather than at once, and when the signal is cut the coil keeps the line beyond it live a moment longer while its current dies away. Stack rings up a column of iron for more turns, and both take longer. The ring is not a wire: nothing crosses it as copper, it only passes on its current. Cut a live coil's feed to nothing and it kicks back: a spark crackles round the ring, and its lines get full strength for a moment before its current dies away, as the collapsing field of a real coil throws a spike. A coil never smelts, fuels or drives a machine.

**Transformer.** Two coils on one column of iron blocks, a bare iron block between their rings so the two lines never touch, are a transformer. Only change crosses the shared iron: when what feeds one coil changes, the other's lines get a short pulse of the size of the change, scaled by their turns, so one turn feeding two doubles it and two feeding one halves it. A steady signal does not cross at all. Turning a lever on or off on one line is a pulse on the other, with no wire between them.

**Induction heating.** A live coil warms its own iron, as an induction hob does: half its current, at most 7, so a coil fed 15 keeps its iron warm, never hot. That melts the snow on it and the ice against it, and the copper and iron joined to it carry the warmth on, to keep a cellar or a path free of frost. It is never hot enough to burn, light coal or smelt anything, and a furnace against it gets no fuel from it: a coil is not a furnace. Heat turned back into a signal to feed the coil, by a thermocouple, loses at least half each time round, so it dies away rather than running on.

**Quartz.** Quartz is piezoelectric, and amethyst, a quartz too, shares both of these.

- **Pressure sensor.** A quartz block or an amethyst block gives the copper touching it a short pulse when it is squeezed: 15 when a creature steps on it, 4 when something lighter lands on it, 15 when a piston moves it. Sneak across and it feels nothing. A doormat that rings a bell, or a piston that reports its own stroke.
- **Clock.** A chiseled quartz block or an amethyst block that is powered rings once a second, every clock in the world on the same beat: a pulse to the copper touching it, and a vibration a sculk sensor hears at the frequency of the signal powering it, so the strength you feed it picks the note.

**Carbon arc lamp.** Put a block of coal on each of a capacitor's two lines, facing each other across one block of air. From half charge the capacitor arcs over the gap in a white flash, light 15 for a moment, and empties; fed, it charges and flashes again, a strobe whose beat is how long the capacitor takes to charge. Bigger capacitors flash slower.

**Filament lamp.** Smelt bamboo and it chars to carbonized bamboo; four of it pack into a piece of charcoal. Placed as it is, carbonized bamboo stands as a thin stalk, carbon that loses 2 and touches only what is at its two ends. Shut it in glass, glass all along its sides and glass or the copper feeding it at its ends, and it is a filament: it glows as bright as the signal reaching it, 0 to 15, where a redstone lamp is only on or off. Leave a side open to the air, or turn it across its feed, and it stays dark. On a capacitor it dims a step at a time as the charge drains.

**Galvanic cell.** A still water source touching potent sulfur is acid. Dip copper and an iron chain in it, both touching the water, and the copper carries a weak, steady 4 for as long as there is iron to eat: power with no redstone at all, far from anything. It eats one of its chains about once an in-game day, at random, and is spent when the last is gone; hang another and it starts again.

**Thermocouple.** Lay a run of iron with copper touching it at both ends: two junctions. Where one junction is warmer than the other, the copper there carries the difference as a signal, up to 15; the copper at the colder end carries nothing. Iron is a poor conductor of heat, so a few blocks of it keep the ends apart. Put black concrete in the sun beside one end and leave the other in shade, and you have a daylight sensor that works by temperature: 7 at noon, less in the morning and evening, nothing at night or in the rain. Magma at one end and blue ice at the other gives a strong, steady one. Copper on iron with no second junction gives nothing, and a coil's ring is never a junction, so a coil never feeds itself from the heat of its own iron.

**Thermostat.** Mercury swells with heat, and cinnabar is mercury ore. A cinnabar block touching copper or iron that reads Hot switches on, giving the copper touching it full strength, and switches off when the metal cools. The setting is where you put it: further along the metal from the fire, the fire has to be hotter for the metal there to read Hot. Block Tip shows "Thermostat, on" or "Thermostat, off".

**Quartz gate.** Quartz is silicon dioxide, and silicon is what transistors are made of. Set a quartz pillar into a copper line, lengthwise, and it is a gate: the line goes in at one end and out at the other, and the strongest signal at any of its four sides, from copper or any redstone power, decides how much passes, the line's strength times the side's over fifteen. Fifteen at the side passes the line whole and nothing shuts it, so it is a switch; anything between dims it. It passes both ways, as a transistor's two ends are built alike, and never makes a signal stronger; put a lightning-rod diode after it for one way. With a capacitor behind it, it samples and holds: open it to charge the capacitor to any strength, shut it, and the capacitor keeps that value. It steps once a redstone tick, as a repeater does. Block Tip shows the signal at its side, "Gate, control 9/15".

## Miniatures

With Minicraft installed, a miniature carries a signal through whatever copper is built inside it. Its pins are the conductor cells on each face, and a signal crosses from one face's pins to another's along the cheapest path of touching conductor cells. Each cell costs its block's resistance shrunk to its size, so a part is exactly what it is made of.

- **Insulated wire.** A copper core wrapped in wool, the core reaching the faces only where you want pins: straight through, an elbow, an elbow up or down, a T, a cross.
- **Crossover.** Two cores that pass each other without touching inside are two lines through one block: a signal fed west comes out east and nowhere else.
- **Multi-core cable.** Several cores in one miniature, each wrapped in its own colour of wool. A full copper block beside a face meets every pin on it, but two miniatures face to face meet core to core by colour, wherever on the face the pins sit: a red core joins only the red core next to it. One block carries a bus of as many lines as you have colours, through any run of cable, and a miniature whose cores part to different faces breaks them out again.
- **Resistor.** An iron core costs what iron does: a straight iron core across the block loses 3, as an iron chain would.
- **Diode.** A lightning rod cell in a core is a diode, as a lightning rod block is: the signal passes from its base to its tip and never back.
- **Fuse.** An iron chain cell in a core is a fuse: a surge that would blow an iron chain on the line blows it too, clearing the chain from the build. The part stays open, through any number of pickings up and placings down, until you rebuild it on the bench.
- **Capacitor.** Two plates of full copper cells, each its own core, with a layer of glass or terracotta cells between them, charge and leak as a built capacitor does, giving their charge to the lines at their pins. Each cell of filling holds its block's worth shrunk by the grid's size, as a thin layer over a small plate holds less. Wool holds nothing here, since wool wraps every core. Block Tip shows "Capacitor 9/15, holds 4", as a full-size one does, and a comparator against the part, or behind the copper at a pin, reads the charge. Its charge is kept when the world closes, as a full-size capacitor's is, but a capacitor part does not arc, ground or blow a fuse.
- **Coil.** A copper core ringing an iron block cell on all four sides is a coil, as a ring of copper blocks round an iron block is: its ring is a wall, it builds up and holds on as a coil does, and kicks back when its feed is cut. It rings more iron cells for more turns. Block Tip shows "Coil".
- **Coupled coils.** Two coils ringing one column of iron cells, with a bare iron cell between the rings, are a transformer in a block: a change in what feeds one pulses the other's pins, scaled by their turns, and a steady signal does not cross. Block Tip shows "Coupled".
- **Galvanic cell.** A still water cell touching potent sulfur, an iron chain cell and a core's copper is a cell, as at full size: the copper's pins carry a steady 4, and the cell eats one chain cell dipped in its water about once an in-game day, with the cell spent when the last is gone. Block Tip shows "Cell, 3 chains left".
- **Quartz gate.** A quartz pillar cell with a separate core at each end and a third at a side is a gate, as a quartz pillar in a copper line is: each end passes what reaches the other, times the side's signal over fifteen. Block Tip shows "Gate, control 15/15".

**Prebuilt parts.** Each is crafted ready-made, and each is a real miniature, size 5, its cores wrapped in white wool, so you can break it down on a bench and change it like anything you built. A recipe always costs at least what is inside the part, so breaking one down never makes material. Place a part and it turns with you, as any miniature does.

| Part | Recipe | What it is |
|---|---|---|
| Insulated Wire | copper ingot, wool, copper ingot in a row | straight through |
| Insulated Elbow | ingot beside wool, ingot below the wool | a turn on the level |
| Insulated Riser | ingot beside wool, ingot below the first | a turn upward |
| Insulated Tee | the wire's row, an ingot under the wool | a three-way split |
| Insulated Cross | wool with an ingot on each side | a four-way split |
| Insulated Crossover | two ingots and two wool, crossed | two lines passing without meeting |
| Diode | wool, copper ingot, lightning rod | one way |
| Fuse | wool, copper ingot, iron chain | blows on a surge |
| Resistor, 2 | wool, coal or charcoal | a coal core |
| Resistor, 3 | wool, iron bars | an iron core |
| Resistor, 5 | wool, mud | a mud core |
| Resistor, 6 | wool, clay ball | a clay core |
| Capacitor, 4 | wool, two copper ingots, glass | holds 4 |
| Capacitor, 7 | wool, two copper ingots, terracotta | holds 7 |
| Coil | wool, copper ingot, iron ingot | one turn |
| Coupled Coils | wool, two copper ingots, iron ingot | a one-to-one transformer |
| Galvanic Cell | wool, copper ingot, iron chain, potent sulfur, water bucket | a steady 4 from its one pin, for three chains |
| Quartz Gate | wool, copper ingot, quartz pillar | a switch or dimmer, the control at its side pin |

The copper on either side has to meet the pins: a pin touches a conductor beside that face. A miniature of wool alone carries nothing, and a chip's cells are only its look, so a chip carries nothing either. A miniature that gives power of its own, its handle switched on or a lever on it, powers the copper touching it as any redstone source does. Heat crosses a core of copper or iron as one more block of its slowest metal; a core with gold, coal or anything else in it carries none. Block Tip names a part as you look at it: "One way, west to east" for a diode, "Resistance 3" for a resistor, "Lossless" for a copper wire, or how many separate lines a cable carries.

## Live copper

A copper line carrying a signal is live, and it does more than light a lamp.

**Shocks.** A wet creature, one in water or out in the rain, standing on live metal is hurt by it, as a magma block hurts, and so is anything swimming in water a live line reaches. A dry creature crosses a live floor unharmed, and carpet laid over the copper keeps everyone off it: an electric fence for a pen, or a trap you switch on. Wool soaks water up, though: carpet or a wool block out in the rain, or with water beside it, is soaked and insulates no longer, and Block Tip says so.

**Frogs.** A frog is a meter, as frogs' legs on a lab bench once were. Sat on live copper it croaks and hops, more often and higher-pitched the stronger the signal: twice a second at 15, about every two seconds at 1. It is never hurt by it, wet or dry, so a penned frog shows you a line is live without anyone touching it.

**Bees.** Bees sense electric fields, as real bees sense the faint charge around a flower. Weakly charged copper, 1 to 7, draws a bee within five blocks to hover over it, as a flower's field would; copper charged 8 or more drives bees away. A weak line can lead bees to a hive, and a strong one keep them from a doorway, with no fence. An angry bee pays no heed. Mind what feeds a weak line: the copper nearest its source is charged more strongly.

**Lightning.** In a thunderstorm, metal armour draws strikes: a player out in the rain in iron, chainmail, gold, copper or netherite is struck more often, more for each piece. A full set draws one every two or three minutes. Leather adds nothing, and a lightning rod in range still takes the strike.

**Bubble columns.** Live metal under water splits it, and the gas rises: the water over it becomes a bubble column pushing up, as over soul sand, and goes back to still water when the power goes. A lift or an item elevator you switch with a lever, and safe to ride: the column carries the signal on up, but its gas wraps whoever rides it up off the metal, so they are not shocked as a swimmer in live water is. Its lowest block, against the metal, still shocks.

**Static.** Walking on carpet builds a static charge, one strength for every four blocks, up to fifteen, and the next copper you step onto takes it with a snap: a short pulse down the line, as strong as the charge. Off the carpet it slowly bleeds away.

Rub a sulfur block with wool or leather in hand, as the first electric machine rubbed a ball of sulfur, and it builds a static charge, two strength a rub up to fifteen, which the copper touching it carries. The charge bleeds away a strength every half second, so the line dies within seconds of the rubbing stopping: put a capacitor on it to keep what you rubbed up. Sneak to place the wool instead.

## Heat

Copper and iron carry heat as well as signal, and cold too. Lava, a magma block, a lit campfire or fire warms the metal touching it; blue ice, packed ice or powder snow chills it. The warmth fades as it travels: copper, a good conductor of heat, loses one degree a block, and iron, a poor one, three, the iron block included though it carries no signal. Gold and water carry no heat.

| Beside it | Warmth | Copper stays warm for |
|-----------|--------|-----------------------|
| Lava | 15 | 15 blocks |
| Fire or a lit campfire | 12 | 12 blocks |
| Magma block | 10 | 10 blocks |
| Powder snow | -5 | |
| Packed ice | -8 | |
| Blue ice | -15 | |

Warmth and cold on the same metal cancel, so a cold line fights a hot one block for block.

Temperature changes what metal costs a signal, as it does in real wire. Hot metal, eight degrees or more, loses one more strength a block; cold metal, eight below or colder, one less, though never below nothing. Chilling an old line wins back a stage of weathering, and new copper or gold gains nothing, since copper is no superconductor. So every line is also a thermometer: a lamp at its end dims when lava comes near.

- **Warm metal** melts the snow lying on it and the ice touching it, keeps the snow off and the water beside it from freezing, and thaws whoever stands on it: no Freezing on a heated floor, even in powder snow country. A heat pipe from a lava pocket keeps a path clear all winter.
- **Hot metal**, eight degrees or more, burns what stands on it, as a magma block does; sneak across, or don't. It softens packed ice to ice.
- **Coal burns.** A block of coal touching hot metal catches fire on top: the carbon resistor is steady where copper weathers, and pays for it near heat.
- **Sunshine.** Black concrete, blackstone, polished blackstone and coal blocks under open sky on a clear day are warm to the metal touching them, seven degrees at noon, falling with the sun to one at dawn and dusk: enough to melt snow, never to burn. A line they warm changes as the sun climbs and sinks, or the rain comes.
- **Coils.** A live coil warms its own iron, at most seven degrees: see Induction heating.
- **Quenching.** Water poured on hot metal boils off in a hiss of steam, and the block it hit goes cold for half a minute, carrying no heat past it: a bucket, a spigot or a dispenser cuts a heat line where you choose.

Block Tip names a metal block Warm, Hot, Cold, Freezing or Quenched as you look at it, and a conductor under carpet Insulated.

## Limits

A copper line of more than **256 blocks** still carries, but its far end may get less signal than it should.

## For server owners

### Village Quests standing

A toolsmith or armorer raises a mast from 15 standing with their village, early in what Village Quests calls Trusted.

### Installing

Server-side, with [Fabric API](https://modrinth.com/mod/fabric-api) and [Pandorical](https://github.com/fatlard1993/pandorical) beside it. Each client needs Pandorical, for the gold and iron slabs and carbonized bamboo, but not this mod. Singleplayer works too.

### Development

Installing and building are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
