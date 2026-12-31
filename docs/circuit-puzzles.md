# Circuit puzzles

With [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions) on the server, copper has a game of its own: a room for each level, something in it to light, open or ring, and only a few blocks to wire it with.

![The first level, First wire, half done: a lever on the floor of a stone brick room, three copper blocks laid in a line from it, and a gap left before the unlit redstone lamp](../screenshots/circuit_puzzles.jpg)

`/pvp play conductive_copper:circuit_puzzles`, or **Play Circuit puzzles** on this mod's page in the mod menu, starts the next level you haven't solved, in a room of your own. Your own things are kept safe until you leave.

The job is one short line on your screen. **Lineworker Tamsin** stands at the side of the room for when you want more than that. She never speaks first: click her and she says exactly what the level wants, and gives hints one at a time: the idea, then a nudge, then the answer. You can page back through the ones you've seen. She can start the level over, take you to any level you've solved or the one after, listed a chapter at a time, and send you on once it's done.

The corner of the screen says what signal is reaching the lamp, bulb or bell. It says nothing of it where that wouldn't help or would give the answer away: **Every second**, **Make a light**, **Not too bright** and **Down to earth**. While something has to hold, it counts the seconds, and says where the count stopped if it breaks.

You build by hand. Each level hands you the blocks it needs, now and then with one to leave out, and an iron pickaxe to take back any you put in the wrong place. Break one of yours with anything else, or with your bare hand, and it comes straight back to you. The room itself, and everything the level built in it, can't be broken. A bell has to be rung by your circuit, not your hand. A level counts once what it asks for has held for a couple of seconds, or for as long as the lineworker says; a bell, once it rings.

![The room of The loft door as a player finds it: a bare floor with one lever, and an iron door standing up on a high ledge at the back](../screenshots/puzzle-the-loft-door.jpg)

![The room of The electric fence as a player finds it: a block of redstone, an iron block, a frog shut in a glass case on a block of copper, and a fence of green copper bars running round to a bell](../screenshots/puzzle-the-electric-fence.jpg)

| Level | The job | What it teaches |
|---|---|---|
| 1. First wire | light a lamp from a lever | copper carries a signal |
| 2. The iron door | open an iron door round a corner | a line can turn, and opens doors |
| 3. Up the wall | light a lamp three blocks up a wall | copper climbs where dust can't |
| 4. Ring the bell | ring a bell from a button on a pillar | a button powers the block it's in |
| 5. Weathered | light a lamp with mostly weathered copper | each stage of weathering costs signal |
| 6. Scrape it | light a lamp through an oxidized line | scraping with an axe wins signal back |
| 7. Over the top | light a lamp behind a glass wall | gold carries and never loses any |
| 8. The loft door | open a door up on a ledge | all of it at once |
| 9. The kick | light a copper bulb past a line no button can reach | a coil kicks back high voltage when its feed lets go, one past 15 for each turn |
| 10. Step it up | light a bulb up on a ledge as a lever flips on | a transformer steps a change up past redstone's 15 |
| 11. Only for you | a door that opens for a person | a [Player Detector](https://github.com/fatlard1993/player-detector)'s plate, only where it's installed |
| 12. Hold that light | keep a lamp lit after the button lets go | two plates with wool between them are a capacitor |
| 13. The mill | keep a lamp lit while its power comes and goes | what fills a capacitor decides how much it holds |
| 14. The doormat | ring a bell with a footstep | quartz squeezed gives a pulse, and a light squeeze a weak one |
| 15. Every second | keep a bell ringing by itself | powered chiseled quartz is a clock |
| 16. The porch light | step on a mark and leave a lamp lit behind you | quartz and a capacitor together, and a small one fills faster |
| 17. Mind the gap | cross a trough with a bucket of water | water carries a signal, badly |
| 18. Sulfur water | light a lamp across a pool | potent sulfur makes water carry twice as well |
| 19. The first battery | light a lamp with no lever and no redstone | copper and iron in sulfur water make a weak current |
| 20. Chill the line | light a lamp down a weathered line | cold wins back a stage of weathering, and does nothing for new copper |
| 21. Thaw | melt the ice in the middle of a line | metal carries heat, copper further than iron |
| 22. No lever | light a lamp from magma and blue ice | iron between a hot end and a cold one makes a signal |
| 23. Light the brazier | set coal alight and leave the wool unburned | hot metal starts fires |
| 24. Make a light | build a lamp from charred bamboo and glass | carbon glows once no air gets to it |
| 25. Not too bright | make a lamp glow just as bright as the one beside it | a filament glows as brightly as its signal |
| 26. The gate | get a signal through a quartz pillar | a signal at its side opens it |
| 27. The booster | get a coil's kick past a repeater | redstone cuts anything over 15 back down to 15 |
| 28. The electric fence | make a fence bite once a second | a coil kicks each time a clock lets it go |
| 29. Down to earth | save a line from lightning | lightning takes the way to mud, across a block of air if it has to |
| 30. Jump start | free a rusted golem with a strike | lightning with no way to earth arcs into what it touches |
| 31. The ice box | keep a [Let's Cook](https://github.com/fatlard1993/lets-cook) ice box cold with no ice in it | cold runs along metal, only where it's installed |

A server without Player Detector leaves out **Only for you**, and the levels after it are numbered one lower there.

![The room of Jump start as a player finds it: a lightning rod on a copper pillar, a block of mud, a green copper golem standing still, and a lever](../screenshots/puzzle-jump-start.jpg)

Most mistakes can be put right by hand. A bucket fills again if a block pushes its water out, a battery's chain is replaced once it's eaten, burned wool comes back once nothing hot touches it, and a blown chain is hung again. The lightning only comes when you throw its lever, never while anyone stands on copper, and the bolt itself hurts nobody. Hot copper does burn feet, unless you sneak over it.

Anything else gone wrong is fixed by **Start over**, which sweeps the room and hands the blocks out again. You stay where you are, unless the room came back round you or you'd be left somewhere dangerous. Dying in a room you're playing alone does the same.

## Settings

An admin can make a preset of it, under **From other mods** among the kinds of match, to play it together: solving the last level wins it. Its starting preset plays in custom mode, survival without flying where a block breaks at a touch.

| Setting | What it does | Default |
|---|---|---|
| Spare blocks | hands out one more of every block a level gives, so one put in the wrong place is not the end of it | off |
