# Rites

A Paper plugin that adds enchantments you earn by performing a ritual. There is no recipe: the ritual is the crafting.

Each rite is a sequence of acts that resembles what it grants. It takes place at an altar you build, needs conditions you can't buy, and burns your offerings if you get it wrong. Each performance enchants one piece. One player can perform any rite, and others can take part.

Works on Paper 26.3 and 26.4 with unmodified clients.

> **Spoilers below.** Players see only hints in the game, so you may want them to work the rite out. To hand someone the instructions, use `/rites book`.

## The Calling

Grants **Magnet**, which draws dropped items to you. It fits chestplates and has three levels, reaching 4, 7 and 10 blocks. Each performance raises it by one level. Sneaking switches it off.

### The altar

- A lodestone, with a bell within two blocks of it
- Four pedestals, each four blocks from the lodestone to the north, east, south and west: chiseled copper, level with the lodestone
- A round floor of 68 iron blocks, level with the ground, reaching from pedestal to pedestal
- Open sky above

The rows of the floor, from north to south, are 5, 7, 9, 9, 9, 9, 9, 7 and 5 blocks long. The block under the lodestone can be anything.

### The rite

1. During a thunderstorm, lay a chestplate on the lodestone and ring the bell.
2. Give the offerings in order: 16 iron blocks to the north, 16 copper blocks to the east, 8 gold blocks to the south, 16 redstone blocks to the west.
3. Walk three laps around the altar sunwise (north to east).
4. Step in to the altar and ring the bell.

Lightning strikes and the chestplate is bound. Take it back with an empty hand.

If the lodestone won't take the chestplate, the message above your hotbar says which part of the altar is wrong.

A wrong or late act breaks the rite, and so does leaving the circle, ringing the bell out of turn or the storm ending. The offerings burn, a pedestal shatters, and the lightning hits someone in the circle instead. The armor always survives. Items that are no part of the rite are refused and break nothing.

## The Vigil

Grants **Night Sight**, permanent night vision while worn. It fits helmets and has one level.

### The altar

- Tinted glass, with a bell within two blocks of it
- Four pedestals, placed as in The Calling: unlit candles of any color, level with the glass
- A round floor of 68 polished blackstone, level with the ground
- Open sky above, and no light from any block within 12 blocks

### The rite

1. On the night of a new moon, lay a helmet on the glass and ring the bell.
2. Give the offerings in order: 16 golden apples to the north, 16 glow ink sacs to the east, 8 eyes of ender to the south, 16 glowstone to the west.
3. Light the candles in the same order, with flint and steel or a fire charge.
4. Keep watch. Each candle in turn burns for 40 seconds, then chimes and turns blue. Only then, put it out with a click.
5. In the dark, sneak beside the altar and look down at the glass for 15 seconds. Light nearby or anyone standing up starts this again. Once your head has been lowered for a second, looking up, straight ahead or away from the glass breaks the rite.
6. Ring the bell.

The candles light themselves and the helmet is bound.

If the rite breaks, or dawn comes first, the candles go out, one of them is destroyed, and everyone in the circle is blinded for 20 seconds.

## Helpers

Whoever stands by a pedestal at the opening bell becomes its bearer. Players make the offering, and tend the candle, at their own point. The caller does the rest. Everyone has to step in to the altar at the end.

Villagers can stand in for players if the caller has traded with them and their profession suits the offering:

| Point | The Calling | The Vigil |
|---|---|---|
| North | toolsmith, weaponsmith, armorer | farmer |
| East | mason, armorer, toolsmith | fisherman |
| South | cleric | cleric |
| West | cleric, librarian | cleric, librarian |

Nitwits will bear anything, but they wander off. Right-click one to fetch it back. If The Calling fails, the lightning may turn a villager into a witch.

## Installing

Put the jar in the server's `plugins` folder and restart. The plugin adds real enchantments, so it can't be loaded without a restart. If you remove the plugin, they disappear from existing items.

## Configuration

`plugins/Rites/config.yml` sets the altar, conditions, offerings and timings of each rite. You can add a rite by combining the same pieces.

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
