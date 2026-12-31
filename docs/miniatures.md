# Miniatures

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

![Four miniatures of white wool as big as houses, their top halves off to show the copper inside. In two, a copper line has a gap with a lightning rod or an iron chain across it. In the third, two copper plates stand either side of glass. In the fourth, copper rings an iron block](../screenshots/inside-four-parts.jpg)

Inside, a part is a small copy of the full-size build: a diode is a copper line with a lightning rod across a gap in it, a fuse has an iron chain there, a capacitor is two copper plates either side of glass, and a coil is a ring of copper round iron.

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

![A white wool miniature with a copper block at each of its four sides. The line from left to right has its lever on and its lamp lit. The lamp at the end of the line crossing it is dark](../screenshots/an-insulated-crossover.jpg)

The copper on either side has to meet the pins: a pin touches a conductor beside that face. A miniature of wool alone carries nothing, and a chip's cells are only its look, so a chip carries nothing either. A miniature that gives power of its own, its handle switched on or a lever on it, powers the copper touching it as any redstone source does. Heat crosses a core of copper or iron as one more block of its slowest metal; a core with gold, coal or anything else in it carries none. Block Tip names a part as you look at it: "One way, west to east" for a diode, "Resistance 3" for a resistor, "Lossless" for a copper wire, or how many separate lines a cable carries.
