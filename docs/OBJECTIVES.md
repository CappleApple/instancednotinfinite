# Dungeon objectives

Advanced dungeon definitions can optionally specify one shared objective. The server tracks progress for the instance, so players in the same run contribute to the same count. Reaching the count completes the instance through the normal exit countdown and cleanup process.

Omitting `objective` preserves existing behavior, including completion offerings. No automatically discovered dungeon receives an objective unless a datapack definition supplies one.

## Define an objective

Place a definition at `data/<namespace>/instanced_dungeons/<path>.json`. Both NeoForge 1.21.1 and Forge 1.20.1 use this path and objective format.

This complete definition creates a snowy igloo run that requires returning three diamonds:

```json
{
  "formatVersion": 1,
  "structure": "minecraft:igloo/top",
  "structureKind": "template",
  "biomes": ["minecraft:snowy_plains"],
  "environment": {"type": "surface"},
  "objective": {
    "type": "return_item",
    "target": "minecraft:diamond",
    "count": 3
  }
}
```

For example, saving it as `data/example/instanced_dungeons/diamond_igloo.json` gives it the dungeon ID `example:diamond_igloo`. The pack must also include a `pack.mcmeta` appropriate for its Minecraft version. Operators can create and enter the run with:

```mcfunction
/dungeon enter example:diamond_igloo
```

To require defeating two zombies instead, replace the `objective` object with:

```json
{
  "type": "defeat_target",
  "target": "minecraft:zombie",
  "count": 2
}
```

| Field | Values | Behavior |
| --- | --- | --- |
| `type` | `defeat_target`, `return_item` | Required completion condition. |
| `target` | Exact namespaced entity or item ID | Required, at most 256 characters. Tags are not supported. Use a living entity type for `defeat_target` or a non-air item for `return_item`. |
| `count` | Integer from 1 to 1,000,000 | Defaults to 1. Total contributions required across the run. |

Malformed objectives reject their dungeon definition. Unknown target IDs prevent instance creation; they are not silently treated as an objective-free dungeon.

## Contributions

**Defeat a target:** a matching living entity must die from damage attributed directly to a server player in that same instance. Player-fired projectiles count when their damage source identifies that player. Environmental deaths and kills by pets do not count. Mobs are matched by entity type, rather than by a particular spawned boss UUID; the objective does not spawn targets or verify that the structure contains them.

**Return an item:** throw matching items into the dungeon-side return portal. Contributions from multiple stacks or players accumulate. The server consumes only the remaining required quantity and leaves excess items in the world. Matching items at the source portal or away from the return portal do not contribute. Items brought from outside the dungeon also qualify; item origin, custom names, and components/NBT are not checked.

Only active instances accept progress. Completed runs stop counting kills and consuming objective items. Other instances have independent progress, even when they use the same dungeon definition.

The generic completion offering cannot bypass an objective, on either portal side. Commands and the completion API remain administrative or integration overrides. Existing lifetime limits can still close an unfinished run.

## HUD and saved progress

Players inside an objective dungeon see a small panel on the left with the target, shared count, and progress bar. It works independently of Jade and portal tooltips, hides with the normal HUD, and clears when the player leaves or disconnects. Newly arriving players receive the current shared progress.

Each instance saves its objective and progress. Datapack reloads affect newly created runs; an existing run keeps its snapshot. Older saved instances without an objective stay objective-free.

Objectives do not add rewards, modify existing loot, or enforce progression between dungeons.
