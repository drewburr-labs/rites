# Rites

A Paper plugin that adds enchantments you earn by performing a ritual. There is no recipe: the ritual is the crafting.

Each rite is a sequence of acts that resembles what it grants. It takes place at an altar you build, needs conditions you can't buy, and burns your offerings if you get it wrong. One player can perform any rite. With helpers, a circle can enhance more items at once.

Works on Paper 26.3 and 26.4 with unmodified clients.

> **Spoilers below.** Players see only hints in the game, so you may want them to work the rite out. To hand someone the instructions, use `/rites book`.

## The Calling

Grants **Magnet**, which draws dropped items to you. It fits any armor piece and has three levels, reaching 4, 7 and 10 blocks. Each performance raises it by one level. Sneaking switches it off.

### The altar

- A lodestone, with a bell within two blocks of it
- Four pedestals, each four blocks from the lodestone to the north, east, south and west: chiseled copper level with the lodestone, on top of an iron block level with the floor
- Open sky above

### The rite

1. During a thunderstorm, lay the armor on the lodestone and ring the bell.
2. Give the offerings in order: 16 iron blocks to the north, 16 copper blocks to the east, 8 gold blocks to the south, 16 redstone blocks to the west.
3. Walk three laps around the altar sunwise (north to east).
4. Step in to the altar and ring the bell.

Lightning strikes and the armor is bound. Take it back with an empty hand.

If the lodestone won't take the armor, the message above your hotbar says which part of the altar is wrong.

A wrong or late act breaks the rite, and so does leaving the circle, ringing the bell out of turn or the storm ending. The offerings burn, a pedestal shatters, and the lightning hits someone in the circle instead. The armor always survives.

### Helpers

Whoever stands by a pedestal at the opening bell becomes its bearer. Players give the offering at their own point. The caller gives the rest. Everyone has to step in to the altar at the end.

| Helpers | Items at once | Offerings |
|---|---|---|
| 0-1 | 1 | normal |
| 2-3 | 2 | 1.5 times |
| 4 | 3 | 2 times |

Villagers can stand in for players if the caller has traded with them and their profession suits the offering:

| Point | Professions |
|---|---|
| North | toolsmith, weaponsmith, armorer |
| East | mason, armorer, toolsmith |
| South | cleric |
| West | cleric, librarian |

Nitwits will bear anything, but they wander off. Right-click one to fetch it back. If a rite fails, the lightning may turn a villager into a witch.

## Installing

Put the jar in the server's `plugins` folder and restart. The plugin adds a real enchantment, so it can't be loaded without a restart. If you remove the plugin, Magnet disappears from existing items.

## Configuration

`plugins/Rites/config.yml` sets the altar, conditions, offerings, timings and capacity of each rite. You can add a rite by combining the same pieces.

Conditions can be required at the opening bell (`begin`) or for the whole rite (`throughout`):

| Condition | Meaning |
|---|---|
| `thunderstorm` | A thunderstorm is under way |
| `open-sky` | Nothing above the altar or its pedestals |
| `night`, `day` | Time of day |
| `moon:new_moon` | Moon phase. Separate several with `\|` |
| `biome:minecraft:desert` | Biome or `#tag`. Separate several with `\|` |
| `darkness:12` | No light from blocks within 12 blocks |

## Commands

| Command | Permission | Default |
|---|---|---|
| `/rites`: list the rites | `rites.about` | op |
| `/rites about <rite>`: full instructions for a rite | `rites.about` | op |
| `/rites book [rite]`: get a book that explains a rite step by step | `rites.book` | op |
| `/rites reload`: reload the configuration | `rites.reload` | op |

## Building

Needs Java 25.

```sh
./gradlew build
```

The jar is written to `build/libs`. [test/server](test/server) has tests that perform rites on real servers.
