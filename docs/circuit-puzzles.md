# Circuit puzzles

With [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions) on the server, copper has a game of its own: a room for each level, something in it to light, open or ring, and only a few blocks to wire it with.

![The first level, First wire, half done: a lever on the floor of a stone brick room, three copper blocks laid in a line from it, and a gap left before the unlit redstone lamp](../screenshots/circuit_puzzles.jpg)

`/pvp play conductive_copper:circuit_puzzles`, or **Play Circuit puzzles** on this mod's page in the mod menu, starts the next level you haven't solved, in a room of your own. Your own things are kept safe until you leave.

**Lineworker Tamsin** stands at the side of the room, says what the level wants, and clicked again gives hints one at a time: the idea, then a nudge, then the answer. She can start the level over, take you to any level you've solved or the one after, and send you on once it's done.

You build by hand. Each level hands you exactly the blocks it needs, and an iron pickaxe to take back any you put in the wrong place. Break one of yours with anything else, or with your bare hand, and it comes straight back to you. The room itself, and everything the level built in it, can't be broken. A bell has to be rung by your circuit, not your hand. A level counts once what it asks for has held for a couple of seconds; a bell, once it rings.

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

Anything gone wrong is fixed by **Start over**, which sweeps the room and hands the blocks out again.

## Settings

An admin can make a preset of it, under **From other mods** among the kinds of match, to play it together: solving the last level wins it. Its starting preset plays in custom mode, survival without flying where a block breaks at a touch.

| Setting | What it does | Default |
|---|---|---|
| Spare blocks | hands out one more of every block a level gives, so one put in the wrong place is not the end of it | off |
