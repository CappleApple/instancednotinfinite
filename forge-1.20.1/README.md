# Instanced Not Infinite — Forge 1.20.1

The Forge port creates finite, temporary dungeon dimensions from registered worldgen structures or NBT templates. Each run has its own terrain, entry and return portals, player return records, and cleanup lifecycle.

This source tree targets Minecraft **1.20.1**, Forge **47.4.10**, and Java **17**. Its mod version is **1.3**. The original NeoForge 1.21.1 implementation remains in the [repository root](../README.md).

Build and gameplay verification are tracked in [Port parity](docs/PORT_PARITY.md). A source port alone does not establish in-game parity.

## Installation

Install `instancednotinfinite-1.20.1-forge-1.3-all.jar` in the server's and every connecting client's `mods` directory. This artifact includes the required MixinExtras runtime; the plain JAR is not the standalone distribution. No separate structure-library or dynamic-dimension mod is required. Structure mods are needed when the configured catalogue references their content.

JEI, EMI, and Jade are optional. The port contains adapters for their Forge 1.20.1 APIs; runtime checks are recorded separately in the parity document. Sable moving contraptions are unsupported in this port.

## Enable a dungeon

The shipping structure catalogue is empty. Start the world once, then edit its `serverconfig/instancednotinfinite-server.toml`:

```toml
[catalogue]
structures = ["minecraft:igloo"]
```

Restart the server or use `/dungeon reload` after changing the catalogue. `/dungeon list` lists available dungeon IDs. A manifestation catalyst opens a selected dungeon when used on a block; an untargeted catalyst selects from the catalogue.

For an exact target, use Minecraft 1.20.1 item NBT syntax:

```mcfunction
/give @s instancednotinfinite:manifestation_catalyst{"instancednotinfinite:manifestation_target":{kind:"dungeon",id:"minecraft:igloo"}}
```

For a vanilla structure-tag pool, configure `structureTags = ["minecraft:village"]` under `[catalogue]`, then use:

```mcfunction
/give @s instancednotinfinite:manifestation_catalyst{"instancednotinfinite:manifestation_target":{kind:"structure_pool",id:"minecraft:village"}}
```

The target must exist in the configured catalogue. NeoForge 1.21.1 component-based `/give` commands do not apply to Minecraft 1.20.1.

To show portal visuals instead of dungeon previews on catalyst items, set this in each client's `config/instancednotinfinite-client.toml`:

```toml
[items]
showDungeonPreviews = false
```

The default is `true`. This applies to inventory icons, held items, and dropped items, including structure-pool catalysts. It does not change the dungeon's manifestation animation.

Instances support shared entry, return portals, completion offerings, vacancy deadlines, and forced collapse. The default completion offering is `minecraft:blaze_powder`. Adventure entry is disabled by default; set `adventureMode = true` under `[instances]` to save and restore each player's prior game mode across entry and return.

Advanced definitions can optionally require players to defeat a target entity type or return items to the instance's return portal. Progress is shared across the run, saved with the instance, and shown in a small HUD. Dungeons without an objective keep their existing completion behavior. See [Dungeon objectives](../docs/OBJECTIVES.md) for the schema and examples.

## Datapacks and configuration

Configuration keys retain the original names. Advanced definitions and recipe tiers use the same JSON schemas, with Minecraft 1.20.1 resource directories:

| Content | Datapack path |
| --- | --- |
| Advanced dungeon definition | `data/<namespace>/instanced_dungeons/<id>.json` |
| Recipe cost tier | `data/<namespace>/portal_recipe_tiers/<id>.json` |
| Item tag | `data/<namespace>/tags/items/<id>.json` |
| Structure registry tag | `data/<namespace>/tags/worldgen/structure/<id>.json` |
| Crafting recipe | `data/<namespace>/recipes/<id>.json` |
| NBT structure template | `data/<namespace>/structures/<id>.nbt` |

Generated recipes are ordinary shaped recipes. An explicit datapack recipe producing a targeted catalyst takes precedence over automatic generation. Its result stores catalyst metadata in item NBT rather than 1.21 data components. Structure analysis caches are written below `config/instancednotinfinite/generated-recipes/`; `recipes.regenerateRecipeCache` requests a one-shot rebuild.

Portal rendering, animations, sound IDs and volumes, catalyst consumption, completion offerings, and lifecycle deadlines remain server-configurable. The default ambient sound is `minecraft:block.portal.ambient`, replacing the 1.21-only trial-spawner sound.

## Building and validation

Run these commands from this directory with Java 17 available:

```powershell
.\gradlew.bat test build
.\gradlew.bat runGameTestServer
```

The installable artifact is `build/libs/instancednotinfinite-1.20.1-forge-1.3-all.jar`. `check` runs `verifyReleaseJarContents` to verify its Java 17 classes, Forge and mixin metadata, artwork, nested MixinExtras runtime, and exclusion of tests, fixture resources, documentation, and pregenerated configuration. Test fixtures are development-only. The live development client is available through `runClient`; optional JEI, EMI, and Jade runtimes can be added with `-PoptionalRuntime`.

For background QA, run `runServer -PparityServer`, wait for full server startup, then run `runClient -PparityClient`. That client profile automatically prepares a hidden, unfocused window with muted audio, blocked mouse capture, and a 30 FPS limit. Write `connect` to `run-parity-client/parity-action.txt` to connect through Minecraft's normal connection screen. Add `-PjeiRuntime`, `-PemiRuntime`, or `-PjadeRuntime` to test integrations separately. These profiles use isolated saves and development-only fixtures.

See [Port parity](docs/PORT_PARITY.md) for test coverage, runtime evidence, and known differences.

## License

[CC BY-NC-SA 4.0 with additional permission for Minecraft modpacks and servers](LICENSE).
