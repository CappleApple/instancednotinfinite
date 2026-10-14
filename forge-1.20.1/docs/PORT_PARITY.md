# Forge 1.20.1 port parity

Comparison target: the repository's NeoForge 1.21.1 implementation. Port target: Minecraft 1.20.1, Forge 47.4.10, Java 17, mod version 1.2.

Statuses describe evidence, not intent. **Pending** means the runtime check has not yet completed. An automated pass refers to checks covered by the suites below, not every possible configuration. GameTests run Minecraft server code; they do not establish visual, audio, or input behavior in a real client.

## Verification matrix

| Feature | Port implementation | Automated runtime | Real client comparison |
| --- | --- | --- | --- |
| Direct structure IDs, structure tags, and pool-only catalogue entries | Ported | Pass | Both clients received six dungeons and one pool catalyst |
| Advanced definitions, weighted selection, and environment inference | Ported | Pass | Remaining variants covered by GameTests |
| Generated exact and pool recipes, explicit recipe precedence, and analysis cache | Ported to 1.20 recipe/NBT APIs | Pass, including crafting and output NBT | Exact/pool item display observed; crafting covered by GameTests |
| Finite terrain, structures/templates, placement modes, and entrance safety | Ported | Pass | Both clients entered generated igloo instances |
| Temporary dimensions, isolated runs, shared instance entry, and reentry policies | Ported | Pass | Client dimension travel observed; isolation/reentry variants covered by GameTests |
| Catalyst targeting, consumption, escrow, cancellation, and failure refunds | Ported to item NBT | Pass | Matching ground-targeted use succeeded in both clients; remaining paths covered by GameTests |
| Miniature preparation, animations, particles, portal geometry, and countdown HUD | Ported | State and geometry tests pass | Forge `GROUND_UP` miniature and loading percentage captured; both opened portals; all six modes not visually tested |
| Paired portals, command/portal entry and return, and void recovery | Ported | Pass | Join, source-portal collision entry, command leave, and void return observed |
| Return records, reconnect/respawn recovery, and Adventure mode restoration | Ported | Pass | Forge remote-player Adventure entry/restoration observed; original Adventure and recovery variants covered by GameTests |
| Completion offerings, vacancy deadlines, forced collapse, unload, and safe deletion | Ported | Pass | Covered by GameTests |
| Natural mob-spawning restrictions and unrelated-structure suppression | Ported | Pass | Covered by GameTests |
| Config reload, datapack reload, commands, and public manifestation entry points | Ported | Pass | Client-facing entry/leave commands observed; remaining paths covered by GameTests |
| Portal sounds and configured volumes | Ported with ambient replacement below | IDs and configured volumes pass | Muted; listening parity unverified |
| EMI catalyst entries | Forge adapter present | Build passes | Exact/pool icons and inventory display matched in both clients |
| Jade portal information | Forge adapter present | Build passes | Original portal target and Forge loading percentage observed; Forge dedicated-server plugin loads cleanly |
| JEI catalyst entries without EMI | Forge adapter present | Build passes | Forge runtime registered six exact and one pool catalyst; search applied; original standalone runtime not checked |
| Sable moving contraptions | Unsupported | Not applicable | Not applicable |

## Version differences

- Catalyst targets and lifecycle overrides use item NBT keys `instancednotinfinite:manifestation_target` and `instancednotinfinite:instance_lifecycle`. The [port README](../README.md) contains 1.20.1 `/give` examples. Existing 1.21 item component syntax is not valid on 1.20.1.
- Minecraft 1.20.1 datapacks use `tags/items/`, `recipes/`, and `structures/`. Advanced dungeon and recipe-tier directories retain their custom names. Vanilla worldgen structure JSON remains under `worldgen/structure/`.
- The ambient default is `minecraft:block.portal.ambient` at volume `0.1`. The original default, `minecraft:block.trial_spawner.ambient_ominous`, does not exist in Minecraft 1.20.1. The other default portal sound IDs and volumes are retained.
- Sable Companion's [upstream build targets Minecraft 1.21.1 and Java 21](https://github.com/ryanhcode/sable-companion/blob/main/libs.versions.toml). This port omits its moving-world adapter. Ordinary-world coordinate, collision, and return behavior remains implemented; this does not provide Sable compatibility.
- EMI and Jade were observed in actual hidden clients. The Forge standalone JEI client registered all seven configured catalysts and accepted a search action; the original standalone JEI runtime was not checked. JEI installed alongside EMI had no active runtime. The optional Mowzie structure-biome bridge requires separate runtime validation with a compatible Mowzie release.

Minecraft 1.21-only structures, items, blocks, and sounds cannot be supplied by a version port. Catalogue entries must refer to content installed in the target 1.20.1 instance.

## Validation procedure

1. Run `gradlew.bat test build` and `gradlew.bat runGameTestServer` from `forge-1.20.1/`. Record failures and the final required-test count.
2. Launch the original and port clients against equivalent fixture catalogues. Keep test instances in the background, mute their volume, and avoid mouse capture where possible.
3. Compare exact/pool catalysts and recipe outputs, a complete manifestation and return, each animation mode, portal HUD and particles, completion and collapse, and Adventure mode restoration.
4. Verify a multiplayer shared run, reconnect recovery, and instance cleanup. Check optional integrations in a separate runtime containing the compatible mods.
5. Record observed results and links to local logs/screenshots below. Leave unobserved behavior pending.

## Results

2026-10-14:

| Gate | NeoForge 1.21.1 original | Forge 1.20.1 port |
| --- | --- | --- |
| Unit tests | 184 passed | 184 passed |
| Build and test-fixture compilation | Pass | Pass |
| Release-artifact verification | Pass | Pass, including both nested MixinExtras layers |
| Required Minecraft GameTests | 64 passed | 67 passed |

The port's additional GameTests cover recipe assembly/NBT and Forge-specific transport. Local evidence is in `build/neoforge-parity-baseline.log`, `forge-1.20.1/build-gametest-second.log`, and `forge-1.20.1/build-final-gates.log`, relative to the repository root. The final Jade registration fix also passed the 184-unit-test build and release-artifact gate in `forge-1.20.1/build-final-jade-fix.log`.

Both instrumented clients connected to their dedicated servers, successfully used a targeted catalyst through Minecraft's `useItemOn` action against the same ground position, and opened a portal. Each received six dungeons, one pool catalyst, and six previews. Their windows were hidden and unfocused, mouse capture was disabled, master volume was `0`, and the frame limit was 30 FPS.

| Client rendering observation | NeoForge original | Forge port |
| --- | --- | --- |
| Snapshot blocks | 134 | 117 |
| Uploaded quads | 423 | 410 |
| Live GPU buffers at miniature observation | 48 | 14 |
| Failed block models | 0 | 0 |

The independently seeded fixture worlds produced different template snapshots. Rendering counters are observations of each world and are not asserted to be identical. The Forge framebuffer capture shows an animated `GROUND_UP` miniature with Jade's loading percentage; the original capture confirms its open-portal target. Exact/pool icons and the EMI inventory display matched. This exercise did not visually test all six animation modes.

Both clients traveled to an instance through join and source-portal collision paths, and command leave and void recovery returned them to the source world. The Forge remote player's persisted game mode was Adventure (`playerGameType=2`) on entry and Survival (`playerGameType=0`) after leaving, restoring the saved prior mode. A live original Adventure transition was not confirmed; Adventure entry/restoration GameTests passed in both editions.

The remaining lifecycle, reconnect, multiplayer isolation, placement, reload, and natural-spawning variants are covered by the passing Minecraft GameTests. Audio remained muted, so listening parity is unverified. The port deliberately substitutes the unavailable 1.21 ambient sound and omits Sable support as described above.

EMI was loaded with its index active, and Jade was active in the client runs. JEI installed alongside EMI had no active runtime (`jeiRuntimePresent=false`). A separate connected Forge client with EMI absent reported `jeiRuntimePresent=true`, registered seven catalysts (six exact and one pool), opened the inventory, and accepted the JEI search action. Its observation is `forge-1.20.1/build/parity-evidence/forge/jei-standalone.txt`. This establishes the Forge adapter's standalone runtime path; the original standalone JEI runtime was not checked.

The Forge Jade common/client registration split loaded on the dedicated server without a client-class distribution error or plugin-load error. The same server restored a six-dungeon, one-pool catalogue and reused five cached analyses. Evidence is in `forge-1.20.1/build-jade-fixed-server.log`.

Local client observations and framebuffer captures are retained under `build/parity-evidence/neoforge/` and `forge-1.20.1/build/parity-evidence/forge/`, relative to the repository root. These evidence directories are ignored by Git.

## Validation limits

Some hidden-client QuickPlay connections timed out around fresh dedicated-server starts. Clean client retries connected without production network changes. Both a normal in-game reconnect and a cold client connecting from the title screen after server readiness succeeded, with an active PLAY connection and no connection fault (`build/parity-evidence/forge/normal-reconnect.txt` and `normal-cold-connect.txt`, relative to this port's evidence directory). A premature reconnect was explicitly rejected while the server was starting. The QuickPlay timeout cause remains unconfirmed; the successful connected sessions support the interaction results above. Server-side reconnect and recovery GameTests passed. The normal connection path after server readiness is the recommended QA workflow.

Audio was muted, all six animation modes were not visually exercised, and optional Mowzie/Distant Horizons runtimes were not part of this client comparison. These observations do not establish exhaustive parity for those cases.
