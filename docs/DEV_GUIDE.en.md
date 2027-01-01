# Display Custom developer and server guide

[简体中文](DEV_GUIDE.md) | English

Display Custom 0.2.3 runs on Paper 26.3 with Java 25 and reads model JSON v1–v15.

## Install and verify

1. Stop the server, replace the previous plugin JAR with `display-custom-0.2.3.jar`, then start the server.
2. Put UTF-8 `<name>.json` model files in `plugins/DisplayCustom/models/`. Subdirectories are scanned recursively. The filename and model ID must match, and model IDs must be unique across the directory tree.
3. Run `/dc reload` and confirm the output includes version 0.2.3 and JSON v1–v15. Existing instances adopt a new model definition when spawned or bound again. If a changed file fails validation or has a duplicate ID, the last valid definition is retained.
4. Use `/dc modelinfo <model>` to inspect animations, tags, item rules, and held-item sockets. Test a placement with `/dc spawn <model>` or a player binding with `/dc use <model>`.

The plugin installs examples including `pelican_bicycle`, `testdoll`, and `whale_girl`. Running `/dc spawn` without a model uses the pelican. Untouched retired examples move to `retired-examples/` during an upgrade. Enable model packs in Minecraft and import them separately when previewing in Display Studio. [Build instructions](../README.en.md#build-from-source)

## Commands and permissions

Permission names below use the `displaycustom.` prefix. `info`, `menu`, and `ui` are enabled by default. The admin permission grants access to the full command set.

| Command | Permission | Behavior |
| --- | --- | --- |
| `/dc help [category]`, `/dc version`, `/dc about`, `/dc pack`, `/dc list`, `/dc modelinfo <model>` | `info` | View help, version, project details, resource packs, instances, or model data |
| `/dc spawn [model]` | `spawn` | Place a model at the player with their horizontal body facing |
| `/dc use <model> [player]` | `use`, plus `use.others` for an explicit target | Bind the model to yourself or another online player. Console callers must name an online player |
| `/dc takeoff`, `/dc showmemodel` | `use` | Remove your binding or toggle self-view |
| `/dc ui playerModelList` | `ui` | Open the GGUI picker. Binding also requires `use` |
| `/dc menu [chest or dialog]` | `menu` | Open your model's action menu |
| `/dc menu <instance-id> [chest or dialog]` | `menu` and `play` | Open a placed model's action menu |
| `/dc block setblock X Y Z <model> <facing>` | `block` | Place a custom block |
| `/dc block give <model> <amount>[components]` | `block` | Give a custom block placement item |
| `/dc block move <id> X Y Z [facing]` | `block` | Move a block with a movement base into an empty cell in a loaded chunk in the same world |
| `/dc play <id> <animation> <speed>`, `/dc stop <id>` | `play` and `stop`, respectively | Play or stop a placed instance. Speed ranges from 0.05 to 20 |
| `/dc remove <id>`, `/dc clear` | `remove` and `clear`, respectively | Remove one instance or clear all placements and bindings |
| `/dc reload` | `reload` | Reload models, settings, and language files |
| `/dc debug playerstatus`, `/dc debug modelIDTag` | `admin` | Toggle animation overlays or instance ID labels globally |

Help categories are `info`, `player`, `models`, `blocks`, and `admin`. In chat, click a category to open it or a command to fill the input field. Both debug settings persist in `instances.json`. The animation panel reports base, parallel, exclusive, and death animations when active.

The model picker uses DisplayCustomGGUI 0.0.2. It shows six models per page. Aim at a card for a summary and left-click for details. Scroll while aiming at the page bar or click its ends to change pages.

### Language files

The server installs `zh_cn.properties`, `zh_tw.properties`, and `en_us.properties` in `plugins/DisplayCustom/lang/`. Set the default via `language` in `config.yml`. Set `use-player-locale: true` to prefer a player's supported locale. Custom catalogs use UTF-8 and preserve message keys and parameters such as `{0}`. Run `/dc reload` to apply changes.

### Try a custom block

Enable `display-custom-block-items.zip` in the client. Use `/dc block give block_example 1`, then right-click while holding the item. To place directly, run `/dc block setblock ~ ~ ~3 block_example south`. Facing accepts the four directions, `up`, `down`, numeric yaw, or `auto`. Use `/dc list` to find the instance ID, then `/dc play <id> activate 1` or `/dc remove <id>`.

Item components can be included in the amount argument, for example `/dc block give block_example 2[minecraft:custom_name={text:"Switch"}]`. Collision, mining, blast resistance, location, and facing persist with placements. Shulker bases can support players and move with pistons. Physics-enabled sulfur cube bases can bounce and are mined by sneaking and left-clicking. Spear hits do not start mining either movement base. [Test procedure](examples/visibility-movement-test.en.md)

## Runtime and editing

- Player animation precedence is sleeping, riding, flying, swimming, climbing, airborne, sneaking, moving on the ground, and standing. Matching tags take precedence over conventional clip names. Sprinting can fall back to walking, and falling can fall back to jumping.
- `itemUse` rules match custom item model IDs, vanilla IDs, item categories, and wildcards in that order. `hold` covers held items, `charge` covers sustained use, and `use` covers discrete events. Keyed bones in parallel clips overlay the base animation. Exclusive clips use the default pose for unkeyed parts. An optional `death` animation runs at the death location.
- By default the model is hidden from its wearer. `/dc showmemodel` toggles that view. Other players see the bound model and the items at its sockets. The vanilla player retains hit detection. Nameplates follow the animated height and disappear while sneaking.
- Placements restore when their world and chunk load. Bindings restore after reconnect or respawn. Back up `instances.json`, model definitions, and resource packs together.
- In Display Studio, set a base pose before adding keyframes, then configure state tags, parallel mode, and item rules in the animation trigger dialog. IK is solved in the editor and exported as poses. Inspect the front, sides, back, and loop endpoints before export. Save editable `.bbmodel` projects separately from server JSON. [Blockbench workflow](blockbench-bridge.en.md)
- The plugin has no fixed model file size or collection quota, and old `limits.*` settings are retired. Per-tick scheduling still distributes work. Browser storage and the server's available resources determine practical model size. [Model protocol](AI_MODEL_SPEC.en.md)

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Unsupported schema or old size-limit error | Check the version printed at startup or by `/dc reload`. Replace the old JAR and restart |
| Reload leaves the old appearance visible | Inspect the model with `/dc modelinfo`, then spawn or bind it again |
| Item action list is blank | Confirm that the JSON has `itemUse`, import it again, and select the matching clip |
| Missing facial features in Minecraft | Check resource pack order and item model orientation. The client applies a 180° Y rotation to ItemDisplay geometry |
| Texture crops appear upside down in the browser | Use the current editor, refresh, and import the resource pack again |

For code entry points and data flow, see the technical reference. [Technical reference](TECHNICAL.en.md) · [Paper API](PLUGIN_API.en.md)
