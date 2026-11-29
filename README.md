# Divinis

An RPG mod for Minecraft 1.21.1, for NeoForge and Fabric.

## Features

- **15 bosses**, each with its own arena, phases, attacks and screen effects. They range from the Minotaur and the
  Golem to the Lich King Azramond, the dragon Ignaroth and the Nameless Creator.
- **Dungeons**: the Labyrinth with puzzles, vaults, keys and an arena.
- **Fishing**: a timing minigame, fishing pools and 40 rods with their own perks.
- **Character**: levels up to 60, three skill trees (Strength, Dexterity, Intelligence) and a fourth slot for one of
  10 skill books. Each book has its own skills.
- **Smithing**: heat ingots in the Smelting Forge, forge weapon parts on the anvil, then pour and quench them at the
  cauldron.
- **Rare metals**: 10 metals, each with weapons, tools and 7 armour sets.
- **Starting city**: a large walled medieval town, generated with a new world: gates, towers, a square with a
  fountain, a cathedral, shops and halls ready for NPCs, and districts of houses. Players join and respawn there.
- **Guild Master**: quests to take and turn in for emeralds and XP, and a quest log to follow them.
- **Item rarity**: every item in the game gets a rarity tier.
- **Arcane enchanting**: the Arcane Enchanting Table takes weapons, armour and tools up to +10 with three tiers of
  enchanting stones; each level makes the item a little better, a failure takes it back two levels, and from +6 it
  shines blue, gold or red.
- **Flame wings**: a key (R by default) puts out wings of fire to fly with: beat them to climb or hover, glide, dive,
  land softly.

## Requirements

- Minecraft 1.21.1 with NeoForge 21.1, or with Fabric Loader 0.16 and [Fabric API](https://modrinth.com/mod/fabric-api)
- [Diegesis](https://modrinth.com/mod/diegesis-api)
- [FTB Library](https://www.curseforge.com/minecraft/mc-mods/ftb-library-forge)
- [Architectury API](https://modrinth.com/mod/architectury-api)

## Building

```
./gradlew build
```

The NeoForge jar is written to `neoforge/build/libs`, the Fabric jar to `fabric/build/libs`. The shared code is in
`common` (built with [Architectury](https://docs.architectury.dev/)).

## License

[MIT](LICENSE)
