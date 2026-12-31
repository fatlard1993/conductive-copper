# Built components

There are no component blocks to craft. A component is something you build out of blocks that follow the [rules](conductors.md); with [Minicraft](https://github.com/fatlard1993/minicraft), a miniature built the same way is one too, and some come crafted ready-made (see [Miniatures](miniatures.md)).

## Diode

![Two copper lines, each with its lever on and a lightning rod lying across a gap in the middle. On the left the rod points back at the lever and the lamp is dark. On the right it points at the lamp, which is lit](../screenshots/diode.jpg)

A lightning rod laid in a copper run touches the line only at its two ends, and passes a signal one way only: in at the end it stands on, out at the end it points to. Fed from the tip, it carries nothing back. Weathering costs it what it costs any copper, and it is still a lightning rod.

## Fuse and ground

![Lightning striking a rod on each of two copper lines that have an iron chain in the middle. The left line ends in mud and its chain is whole. The right line has no mud and its chain is bursting into sparks](../screenshots/fuse.jpg)

Lightning striking a rod joined to a copper line sends a surge through all of it, diodes or not, and the line decides where it goes, the first of these it can:

- **Grounded**, with still water in the line or mud touching it: into the earth, harming nothing.
- **Gapped**, with one block of air between the line and mud, still water, or another line that is grounded: a spark gap. No signal crosses air, so the gap leaves your circuit alone, but a surge jumps it with a crackle and goes to ground. Two blocks of air are too far.
- **Fused**, with an iron chain in the line: iron is the weak point, so every chain in the line blows, and the line stays open until you hang a new one.
- **Neither**: it arcs. Anything standing on the line near the rod is shocked, and for a moment the metal by the rod carries 31, the most it can, shocking whoever is wet on the line or swimming in water it reaches, and carpet laid over the copper may catch fire. The line is overloaded: every block of its metal is hot for twenty seconds, hot enough to burn feet, and wool or carpet touching it smoulders and catches. A fuse that blows spares the line this, which is what a fuse is for.

Mud in the line itself grounds it as well as mud beside it. A rod on the roof wants a line down to mud or water, as a real lightning conductor wants its earth.

## Capacitor

![Two walls of glazed terracotta, each pressed between two plates of copper two blocks square, with a lever and a lamp. Both levers are off. The left lamp is dark and the right one is still lit](../screenshots/capacitor.jpg)

Two parallel plates of full copper blocks, one block apart, with a layer between them that does not conduct. What the layer is decides how much it holds:

| Between the plates | Holds, per block |
|--------------------|------------------|
| Wool | 1 |
| Glass | 2 |
| Terracotta | 4 |
| Glazed terracotta | 8 |

Bigger plates hold more, one block of filling at a time. Air holds nothing, so two copper lines laid a block apart, a common compact layout, stay two plain lines.

Feed either plate and the capacitor charges toward the feed's strength, fast at first and then slower; the more it holds, and the more its plates have weathered, the longer it takes. Both plates give their lines its charge, so when the feed goes the lines stay live while the charge lasts: a lamp that fades out instead of snapping off, or a delay measured in blocks of terracotta. A comparator reading a plate reads the charge, 0 to 15. It leaks slowly, four times as fast in rain or with water touching it, and a line to ground, mud or still water, empties it at once. Block Tip shows the charge and what it holds.

Join a charged capacitor's plates, with copper or with lines that meet, and it empties at once as a surge through whatever joins them: grounded, it goes to earth; from half charge up it blows any iron chain in the way; with neither, it arcs, half as hard as lightning at full charge and more weakly the less it held, and only from 12 up does it leave the line hot enough to burn. A capacitor whose plates are joined holds nothing, since one line feeding both gives no difference across it. An arc touching an oxidized copper golem statue scrapes a stage of oxidation off it, one jolt at a time: a defibrillator.

## Coil

![Two rings of eight copper blocks, each round one iron block, with a lever on one side and a lamp on the other. The left lever is off and its lamp dark, the right lever is on and its lamp lit](../screenshots/coil.jpg)

Ring an iron block with copper on all four sides, corners or not, and it becomes a coil, which resists change. A signal reaching the ring from outside builds up in it over a second or two rather than at once, and when the signal is cut the coil keeps the line beyond it live a moment longer while its current dies away. Stack rings up a column of iron for more turns, and both take longer. The ring is not a wire: nothing crosses it as copper, it only passes on its current. Cut a live coil's feed to nothing and it kicks back: a spark crackles round the ring, and its lines get a moment past anything redstone makes, 15 and one more for each turn, enough to shock, before its current dies away, as the collapsing field of a real coil throws a spike. A coil never smelts, fuels or drives a machine.

## Transformer

![Two stacks, each a ring of copper round an iron block at the bottom, a bare iron block in the middle and another copper ring round iron on top. On the left the lever and the copper bulb on the top ring are off. On the right the lever on the bottom ring is on and the bulb on the top ring is lit](../screenshots/transformer.jpg)

Two coils on one column of iron blocks, a bare iron block between their rings so the two lines never touch, are a transformer. Only change crosses the shared iron: when what feeds one coil changes, the other's lines get a short pulse of the size of the change, scaled by their turns, so one turn feeding two doubles it and two feeding one halves it. Past redstone's 15 a coil holds only one more for each turn it has, so doubling 15 on two turns gives 17, and it takes sixteen turns to reach the 31 metal can carry. A steady signal does not cross at all. Turning a lever on or off on one line is a pulse on the other, with no wire between them.

## Induction heating

![Two rings of copper round an iron block, each with a block held in glass at its right side. On the left the lever is off, snow covers the ring and the block is ice. On the right the lever is on, the ring is bare and the ice has turned to water](../screenshots/induction.jpg)

A live coil warms its own iron, as an induction hob does: half its current, at most 7, so a coil fed 15 keeps its iron warm, never hot. That melts the snow on it and the ice against it, and the copper and iron joined to it carry the warmth on, to keep a cellar or a path free of frost. It is never hot enough to burn, light coal or smelt anything, and a furnace against it gets no fuel from it: a coil is not a furnace. Heat turned back into a signal to feed the coil, by a thermocouple, loses at least half each time round, so it dies away rather than running on.

## Quartz

Quartz is piezoelectric, and amethyst, a quartz too, shares both of these.

### Pressure sensor

![Two rows of a quartz block, a copper block and a copper bulb. Nothing stands on the left quartz and its bulb is dark. A pig stands on the right quartz and its bulb is lit](../screenshots/pressure-sensor.jpg)

A quartz block or an amethyst block gives the copper touching it a short pulse when it is squeezed: 15 when a creature steps on it, 4 when something lighter lands on it, 15 when a piston moves it. Sneak across and it feels nothing. A doormat that rings a bell, or a piston that reports its own stroke.

### Clock

![Two rows of a lever, a chiseled quartz block, two copper blocks and a lamp. The left lever is off and its lamp dark, the right lever is on and its lamp is lit in the middle of a pulse](../screenshots/quartz-clock.jpg)

A chiseled quartz block or an amethyst block that is powered rings once a second, every clock in the world on the same beat: a pulse to the copper touching it, and a vibration a sculk sensor hears at the frequency of the signal powering it, so the strength you feed it picks the note.

## Carbon arc lamp

![Two capacitors of copper and blue wool, each with a block of coal on both plates and a gap of air between the coal. The left one is dark. White sparks jump the gap in the right one and light up the floor](../screenshots/arc-lamp.jpg)

Put a block of coal on each of a capacitor's two lines, facing each other across one block of air. From half charge the capacitor arcs over the gap in a white flash, light 15 for a moment, and empties; fed, it charges and flashes again, a strobe whose beat is how long the capacitor takes to charge. Bigger capacitors flash slower.

## Filament lamp

![Six stalks of carbonized bamboo shut in glass along one line of exposed copper at night, with a lever switched on at the left end. The wall behind is bright at the left and falls into the dark toward the right](../screenshots/filament-lamp.jpg)

Smelt bamboo and it chars to carbonized bamboo; four of it pack into a piece of charcoal. Placed as it is, carbonized bamboo stands as a thin stalk, carbon that loses 2 and touches only what is at its two ends. Shut it in glass, glass all along its sides and glass or the copper feeding it at its ends, and it is a filament: it glows as bright as the signal reaching it, 0 to 15, where a redstone lamp is only on or off. Leave a side open to the air, or turn it across its feed, and it stays dark. On a capacitor it dims a step at a time as the charge drains.

## Galvanic cell

![Two pots of water, each with yellow potent sulfur behind, glass in front, and copper leading to a lamp on the left. The left pot has only stone at its other side and its lamp is dark. The right one has an iron chain there and its lamp is lit](../screenshots/galvanic-cell.jpg)

A still water source touching potent sulfur is acid. Dip copper and an iron chain in it, both touching the water, and the copper carries a weak, steady 4 for as long as there is iron to eat: power with no redstone at all, far from anything. It eats one of its chains about once an in-game day, at random, and is spent when the last is gone; hang another and it starts again.

## Thermocouple

![Two rows of a lamp, a copper block, three iron blocks and another copper block. The left one has plain stone against its iron and its lamp is dark. The right one has magma against one end of its iron and blue ice against the other, and its lamp is lit](../screenshots/thermocouple.jpg)

Lay a run of iron with copper touching it at both ends: two junctions. Where one junction is warmer than the other, the copper there carries the difference as a signal, up to 15; the copper at the colder end carries nothing. Iron is a poor conductor of heat, so a few blocks of it keep the ends apart. Put black concrete in the sun beside one end and leave the other in shade, and you have a daylight sensor that works by temperature: 7 at noon, less in the morning and evening, nothing at night or in the rain. Magma at one end and blue ice at the other gives a strong, steady one. Copper on iron with no second junction gives nothing, and a coil's ring is never a junction, so a coil never feeds itself from the heat of its own iron.

## Thermostat

![Two rows of a campfire, a copper block, a red cinnabar block, another copper block and a lamp. The left fire is out and its lamp dark, the right fire is burning and its lamp lit](../screenshots/thermostat.jpg)

Mercury swells with heat, and cinnabar is mercury ore. A cinnabar block touching copper or iron that reads Hot switches on, giving the copper touching it full strength, and switches off when the metal cools. The setting is where you put it: further along the metal from the fire, the fire has to be hotter for the metal there to read Hot. Block Tip shows "Thermostat, on" or "Thermostat, off".

## Quartz gate

![Two copper lines, each with its lever on, a quartz pillar lying in the middle and a second lever beside the pillar. The left side lever is off and the lamp dark, the right side lever is on and the lamp lit](../screenshots/quartz-gate.jpg)

Quartz is silicon dioxide, and silicon is what transistors are made of. Set a quartz pillar into a copper line, lengthwise, and it is a gate: the line goes in at one end and out at the other, and the strongest signal at any of its four sides, from copper or any redstone power, decides how much passes, the line's strength times the side's over fifteen. Fifteen at the side passes the line whole and nothing shuts it, so it is a switch; anything between dims it. It passes both ways, as a transistor's two ends are built alike, and never makes a signal stronger; put a lightning-rod diode after it for one way. With a capacitor behind it, it samples and holds: open it to charge the capacitor to any strength, shut it, and the capacitor keeps that value. It steps once a redstone tick, as a repeater does. Block Tip shows the signal at its side, "Gate, control 9/15".
