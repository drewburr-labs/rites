# Rites

A Paper plugin that adds enchantments you earn by performing a ritual. There is no recipe: the ritual is the crafting.

Each rite is a sequence of acts that resembles what it grants. It takes place at an altar you build, needs conditions you can't buy, and burns your offerings if you get it wrong. One player can perform any rite, and others can take part.

Works on Paper 26.3 and 26.4 with unmodified clients.

> **Spoilers below.** Players see only hints in the game, so you may want them to work the rite out. They find their way in through [torn pages](#torn-pages). To hand someone the instructions, use `/rites book`.

## Torn pages

Each rite has a page hidden in chests. It hints at what the rite gives, and says exactly how to turn it into the book that explains everything. One page is enough.

| Page | Found in | Chance per chest |
|---|---|---|
| The Calling | Mineshafts, trial chambers | 10% |
| The Vigil | Ancient cities | 10% |
| The Tithe | Nether fortresses, bastions | 20% |
| The Return | Desert pyramids, strongholds | 15% |

Pages only appear in chests nobody has opened yet, so existing worlds have them too.

### The reading

The altar is the same for every page:

- A lectern
- Four bookshelves level with the lectern, each four blocks from it to the north, east, south and west
- A candle on top of each, of any color

It has to be dark, with a light level of 4 or less around the lectern. Outdoors that means night, and in a closed room any time will do.

1. Right-click the lectern with the page.
2. Use an empty book and quill on it, which is used up.
3. Watch the candles light up, one after another.
4. Walk to them and right-click them in the same order. There are three rounds, of three, four and five flames.
5. Bow: sneak by the lectern and look down at it for 3 seconds.

The page becomes the book. A mistake, taking too long or walking away costs the book and quill, but never the page.

## Beginning a rite

Right-click the centre of the altar with the book of that rite. It isn't used up, and players can copy it. Everyone else can take part without one. A deep toll tells everyone nearby that a rite has begun.

If something is missing, the book lists all of it: blocks, offerings, and what the sky should look like. Nothing is taken until everything is right.

### What it looks like

Runes circle the altar and the sky above it, and a column of light rises as the rite goes on, so that everyone around can tell something is happening. Each rite ends in its own way. The runes are letters, for those who can read them. `effects` in the config turns all of this down or off.

## The Calling

Grants **Magnet**, which draws dropped items to you. It fits chestplates and has three levels, reaching 4, 7 and 10 blocks. Each performance raises it by one level. Sneaking switches it off.

### The altar

- A lodestone
- Four pedestals, each four blocks from the lodestone to the north, east, south and west: chiseled copper, level with the lodestone
- A round floor of 68 iron blocks, level with the ground, reaching from pedestal to pedestal
- Open sky above

The rows of the floor, from north to south, are 5, 7, 9, 9, 9, 9, 9, 7 and 5 blocks long. The block under the lodestone can be anything.

### The rite

1. During a thunderstorm, lay a chestplate on the lodestone, then use the book on it.
2. Give the offerings in order: 16 iron blocks to the north, 16 copper blocks to the east, 8 gold blocks to the south, 16 redstone blocks to the west.
3. Walk three laps around the altar sunwise (north to east).
4. Bow: sneak close to the lodestone and look down at it for 5 seconds. Helpers bow too. Once your head is lowered, looking up or away breaks the rite.

Lightning strikes and the chestplate is bound. Take it back with an empty hand.

If the lodestone won't take the chestplate, the message above your hotbar says which part of the altar is wrong.

A wrong or late act breaks the rite, and so does leaving the circle or the storm ending. The offerings burn, a pedestal shatters, and the lightning hits someone in the circle instead. The armor always survives. Items that are no part of the rite are refused and break nothing.

## The Vigil

Grants **Night Sight**, permanent night vision while worn. It fits helmets and has one level.

### The altar

- Tinted glass
- Four pedestals, placed as in The Calling: unlit candles of any color, level with the glass
- A round floor of 68 polished blackstone, level with the ground
- Open sky above, and no light from any block within 12 blocks

### The rite

1. On the night of a new moon, lay a helmet on the glass, then use the book on it.
2. Give the offerings in order: 16 golden apples to the north, 16 glow ink sacs to the east, 8 eyes of ender to the south, 16 glowstone to the west.
3. Light the candles in the same order, with flint and steel or a fire charge.
4. Keep watch. Each candle in turn burns for 40 seconds, then chimes and turns blue. Only then, put it out with a click.
5. In the dark, sneak beside the altar and look down at the glass for 15 seconds. Light nearby or anyone standing up starts this again. Once your head has been lowered for a second, looking up, straight ahead or away from the glass breaks the rite.

The candles light themselves and the helmet is bound.

If the rite breaks, or dawn comes first, the candles go out, one of them is destroyed, and everyone in the circle is blinded for 20 seconds.

## The Tithe

Grants **more hearts, for good**, to everyone who takes part. You keep them when you die. The size of the altar decides how many hearts you end up with, and a larger one includes everything the smaller ones give, so you can skip straight to the hardest. A size you have outgrown gives you nothing, but you can still help others through it.

### The altar

- Crying obsidian
- A diamond floor of red nether bricks, level with the ground
- A cauldron at each of its four points, level with the crying obsidian

The larger the diamond, the more hearts and the worse the monsters. The number of people is a limit, not a requirement.

| Center to point | Floor blocks | Most people | Hearts afterwards |
|---|---|---|---|
| 7 | 112 | 2 | 11 |
| 10 | 220 | 4 | 13 |
| 13 | 364 | 6 | 16 |
| 16 | 544 | 8 | 20 |

### The rite

1. Lay a totem of undying on the crying obsidian, and the offerings on the cauldrons: 1 heart of the sea to the north, 4 to 10 ghast tears to the east, 1 to 4 wither skeleton skulls to the south, 1 to 4 echo shards to the west. Larger diamonds take more. Take your time: a wrong gift is refused, and an empty hand takes one back.
2. At night, everyone steps inside without armor or shields, and one of you uses the book on the crying obsidian. If everything is right, that takes the offerings and the rite begins. If not, it says why and nothing is lost.
3. One cauldron glows, starting in the north. Everyone right-clicks it with a sword or an axe. Each cut lowers your maximum by a heart and a half until the end, and always costs at least half a heart.
4. Step back. Three seconds after the last cut, monsters rise around that cauldron. Kill them all, and the next cauldron glows.
5. When the last monster of the fourth wave dies, it is done.

Nothing heals you during the rite. The monsters can't leave the diamond, drop nothing, harm no blocks, and ignore everyone outside. They hit as hard as on normal difficulty, whatever yours is, unless you change `monster-damage`.

You don't die in the rite. You fall, and someone can raise you by right-clicking you, which costs them a heart. If one person is still standing at the end, everyone gets their hearts. Losing your connection counts as falling. When you are raised, and when the rite ends, withering and burning stop and nothing can hurt you for two seconds.

The rite breaks if everyone is down, or if anyone leaves, wears armor, holds a shield, fights with anything but a sword or an axe, or takes too long. Everyone in it then loses half their hearts for 7.5 to 15 minutes, depending on the size. The time only runs while you are online.

### Outsiders

Watching from outside is safe. Stepping inside hurts more every second and kills in about five, whatever you wear, but doesn't break the rite. Hitting, healing or raising anyone, hitting a monster, touching a block, or sending anything in does. Whoever does it is named to everyone nearby, loses half their hearts for twice as long as the group, and has the remaining monsters to deal with.

## The Return

Binds one piece of gear to you with **Soulbound**: when you die, it stays with you. It works on anything that wears out, such as armor, weapons, tools and elytra. It only knows whoever performed the rite. If someone else dies with it, it drops.

### The altar

- A sculk catalyst
- Four soul lanterns, each four blocks from it to the north, east, south and west, level with the catalyst
- A round floor of 68 sculk, level with the ground
- Open sky above

You can grow the floor. Whatever dies beside a sculk catalyst turns the ground around it to sculk, if that ground is dirt, stone, sand or the like.

### The rite

1. On the night of a full moon, lay the piece on the catalyst and the offerings on the lanterns: 1 name tag to the north, 8 leads to the east, 16 ender pearls to the south, 1 netherite ingot to the west. An empty hand takes them back.
2. Use the book on the catalyst.
3. Bow: sneak close to it and look down at it for 5 seconds. Then you die. Your body stays, and your soul breaks into four pieces.
4. The pieces lie 45 blocks from the altar, one in each direction, and you wake up near one of them. A thread of light leads to the nearest. Once you have all four it leads home. Touch your body within 90 seconds. As a soul you can't fight or use anything, and nothing but the spirits can touch you.
5. Two spirits hunt you. Each piece you find wakes another and makes all of them faster, until they are quicker than you can sprint. When you are whole they wait around your body. Each touch throws you back, and the third is the last. Anyone else can see them and strike them down.

If you are too late, taken, or leave the server, you really die at the altar and drop what you carry. The offerings are gone. The piece stays on the altar.

## Helpers

This is about The Calling and The Vigil.

Whoever stands by a pedestal when it begins becomes its bearer. Players make the offering, and tend the candle, at their own point. The caller does the rest. Everyone has to step in to the altar at the end, and players bow.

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

`plugins/Rites/config.yml` sets the altar, conditions, offerings and timings of each rite. The Tithe has its own section, with the waves for each size. You can add a rite by combining the same pieces.

Conditions can be required to begin (`begin`) or for the whole rite (`throughout`):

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
| `/rites page <rite>`: get the torn page about a rite | `rites.book` | op |
| `/rites forgive [players]`: give back hearts lost to a broken Tithe | `rites.forgive` | op |
| `/rites hearts <player> <extra>`: set how many extra hearts someone has, 0 to reset them | `rites.hearts` | op |
| `/rites reload`: reload the configuration | `rites.reload` | op |

## Building

Needs Java 25.

```sh
./gradlew build
```

The jar is written to `build/libs`. [test/server](test/server) has tests that perform rites on real servers.
