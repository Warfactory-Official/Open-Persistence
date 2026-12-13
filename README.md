# Open Persistence

Logging out no longer takes you out of the world. When a player leaves a multiplayer server, a **body** stays behind where they stood: same skin, same name, wearing their armour and holding their items. It stays there until they come back, and anyone can kill it while they are gone.

An open-source reimplementation of *Persistent Players*.

## How it works

**On logout** a body spawns in the player's place, carrying over:
- skin, cape and visible skin layers
- armour and held items
- health, air, burning and potion effects
- accessory slots from supported mods (see [Supported mods](#supported-mods))

**While the player is offline** the body:
- stands still and looks around (or lies down, see `offline_players_sleep`)
- can be hit, pushed and killed by players, mobs and the environment
- never despawns, even on Peaceful or with mob spawning turned off

**On login** the player takes over the body: they appear where it is now, with its current health, effects, and any wear their armour took. The body disappears.

**If the body is killed** the player's inventory, armour and accessories drop where it died, or go into a grave or corpse if a supported grave mod is installed. The player's save is updated, so they come back dead and respawn as normal. Nothing is duplicated if the player rejoins at the same moment the body dies.

**Not affected:**
- single-player worlds, including worlds opened to LAN (bodies only appear on a dedicated server)
- players in spectator mode
- players in creative mode, unless `persist_creative_players` is on. A creative player's body cannot be damaged.

## Downloads

Each jar is built for one Minecraft version and one loader. Pick the one that matches both. It must be installed on the server **and** on every client.

| Minecraft | Loaders |
|---|---|
| 1.20.1 | Forge, Fabric |
| 1.21.1 | NeoForge, Fabric |
| 26.1, 26.2, 26.3 | NeoForge, Fabric |

## Supported mods

All of these are optional. Open Persistence detects them when they are installed and works the same without them.

| Mod | Versions | What it adds |
|---|---|---|
| [Curios](https://www.curseforge.com/minecraft/mc-mods/curios) | 1.20.1+ Forge / NeoForge | Curio slots are carried by the body, given back on login, and dropped when the body dies. |
| [Corpse](https://www.curseforge.com/minecraft/mc-mods/corpse) | 1.20.1+ Forge / NeoForge | A killed body leaves a corpse holding the player's items. Chosen over GraveStone when both are installed. |
| [GraveStone](https://www.curseforge.com/minecraft/mc-mods/gravestone-mod) | 1.20.1+ Forge / NeoForge | A killed body leaves a grave holding the player's items. |
| wflib, WFMedical and wflib content packs (e.g. MineAssault) | 1.21.1 NeoForge | See below. |

With **wflib** (needs 1.8.49 or newer) on 1.21.1 NeoForge:
- The body's armour stops hits the same way it does on a player, and wears down. That wear stays when the player logs back in.
- The body shows the player's worn backpack, plate carrier (with its plates) and mask, and carries them back on login.
- A killed body becomes a wflib corpse holding everything the player had, worn gear included.
- With **WFMedical**, hits on the body cause injuries like hits on a player do, and the player keeps their medical state across logout.

Accessory and grave mods only exist for Forge and NeoForge. **On Fabric, accessory support is unavailable and a killed body always drops its items on the ground.**

## Configuration

| Option | Default | Effect |
|---|---|---|
| `persist_creative_players` | `false` | Creative-mode players also leave a body. That body cannot be damaged. |
| `offline_players_sleep` | `false` | Bodies lie down instead of standing and looking around. Each client draws the pose from its own config, so set this the same on the server and on clients. |
| `better_logging` | `false` | Extra log output for troubleshooting. |

Config file:

| Loader | File |
|---|---|
| Forge 1.20.1, NeoForge 1.21.1 – 26.2 | `config/openpersistence-common.toml` |
| NeoForge 26.3 | `config/openpersistence-local.toml` |
| Fabric | `config/openpersistence.json` |

## Building

JDK 25: `./gradlew build`. Jars land in `versions/<mc>/<loader>/build/libs/`.

## License

GPL-3.0

## Authors

MrNorwood
