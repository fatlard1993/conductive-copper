# Conductive Copper - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Installation

Install server-side alongside its declared dependencies (see `fabric.mod.json`). Clients need Pandorical, which brings them the gold and iron slabs and carbonized bamboo. Version targets live in `gradle.properties` (Minecraft, loader, Fabric API) and `fabric.mod.json` (Java).

## Building from Source

```bash
./gradlew build
```

The built jar will be in `build/libs/`.

## Key files

| File | What it is |
|---|---|
| `puzzle/Talk` | the words of the puzzles' board and dialogs, and how much of a kit somebody is owed, kept free of PvP Dimensions so unit tests can load it |
| `puzzle/CircuitPuzzles` | the circuit puzzles, a game of PvP Dimensions declared as its `pvp-dimensions-game` entrypoint and so loaded only beside it: each level built, checked once a second, what the player may break, the goal line on the corner board, the lineworker's talk and hints |
| `puzzle/Puzzles`, `puzzle/Room` | the levels, each with its task, hints, kit, answer, near miss and check, and what its room does of itself once a second; the room they are built in, swept bare between levels |

## Testing

Each circuit puzzle's last hint is its answer, and the level carries that answer as blocks. `PuzzleHintsTest` checks every level has three hints and an answer; the `PuzzlesWire` gametest builds each level, checks it is not solved as built nor by its near miss, then builds its answer and checks it holds; `CircuitPlay` starts the game through `/pvp play` and solves the first level. With `-Ppictures` it first takes the docs page's picture, `screenshots/circuit_puzzles`, of that level half wired (cut with `mc-shots --crop 160,220,1760,900`). They need PvP Dimensions built (`mc-build pvp-dimensions`), which the build compiles against, and play the Player Detector and Let's Cook levels when `../player-detector` and `../lets-cook` are built at the version they declare. Add a level at the end of those that need no other mod's block: a player's progress is a count of levels solved, so one put in earlier moves everybody's.

```
xvfb-run -a -s "-screen 0 2048x1152x24" ./gradlew runClientGameTest -Ptest.level=full
```

## The docs site

`site/` makes https://fatlard1993.github.io/conductive-copper/ out of the README, this file, `docs/` and the pages in `site/pages`. In `site`, `bun install`, `bun test` and `bun run build` make it in `site/build`; a push to main publishes it. A page or picture a link names has to be there, or it does not build.

`site/shots/take` retakes its pictures and the docs', a group at a time, in a copy of the checkout. It says what it needs at the top.
