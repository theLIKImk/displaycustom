# Display Custom model JSON reference

[简体中文](AI_MODEL_SPEC.md) | English

This reference covers Display Custom 0.2.3 and schemas v1–v15. Use it when authoring models or prompting a model generator. [Quick start](DEV_GUIDE.en.md) · [Blockbench authoring](MODEL_TAGS.en.md)

## 1. Authoring and delivery

Deliver a UTF-8 model JSON named `<name>.json`, plus any custom resource pack it needs. Keep Minecraft asset keys separate from disk paths. Check that files and resource references resolve, and test one placed or bound instance before scaling up.

## 2. Top-level fields

| Field | Rule |
| --- | --- |
| `version` | Integer. Choose a schema version that supports all used features |
| `name` | Matches the filename stem and `[a-z0-9_-]{1,48}` |
| `parts` | Nonempty array of display parts |
| `groups` | Optional transform nodes, including bones |
| `animations` | Optional object of named clips |
| `info` | Optional model metadata |
| `actionMenu`, `block`, `equipmentAppearance`, `animationGroups` | Optional feature data described below |

Use standard JSON without comments, duplicate keys, trailing commas, or non-finite numbers. Part and group IDs share one namespace and match `[a-zA-Z0-9_-]{1,48}`. Avoid `constructor`, `prototype`, and `__proto__`. For new content use current resource references and named clips. Legacy `color`, `playback`, `swing`, and `phase` exist for compatibility. Version 0.2.3 removes the former model file and collection quotas.

## 3. Coordinates and transforms

One unit is one Minecraft block. Use +Y up, +Z forward, and Y = 0 at the feet. Position, rotation, and scale are local XYZ vectors with exactly three finite numbers.

| Channel | Range per axis for ordinary models |
| --- | --- |
| `position` | −32 to 32 blocks |
| `rotation` | −360° to 360° in XYZ Euler order |
| `scale` | 0.01 to 16 |

```text
M = M_parent × T(position) × T(pivot) × Rx × Ry × Rz × S(scale) × T(-pivot)
```

Parts use their type-specific anchor. Block parts are authored around the center and the server compensates for the native block corner. Public color items are centered cubes. Native item geometry follows its resource model and text uses the native text anchor. Positive Z rotation turns local +X toward +Y. Positive Y rotation turns local +Z toward +X. Rotating from 0° to 360° performs a full turn. Interpolation is numeric and preserves the authored direction.

## 4. Display parts

Each part has an `id`, position, rotation, and scale. Set `type` and `material` explicitly for new models. An optional `group` points to a group or bone. For items and text, `IRON_BLOCK` can be used as a compatible fallback material.

### Block

Use `type:"block"` with a supported Bukkit block material such as `CYAN_CONCRETE`. For editor-compatible material names, use the concrete colors, `IRON_BLOCK`, `GOLD_BLOCK`, `SEA_LANTERN`, or `GLASS`. Use a public-color item cube to represent an arbitrary RGB color.

### Item

Use `type:"item"` with a valid non-air Bukkit `itemMaterial`, defaulting to `PAPER`. Optional `itemModel` overrides the item appearance. Keys follow `[a-z0-9_-]+:[a-z0-9_-]+(?:/[a-z0-9_-]+)*`. For example, set `"itemModel":"display_custom:colors/123abc"`. Use the v1.1 resource pack for any 24-bit RGB value. Named colors and legacy RGB keys remain supported. [Color pack](https://github.com/theLIKImk/displaycustom/releases/tag/assets)

### Text

Use `type:"text"` with plain `text` of up to 1,024 UTF-16 units and 16 explicit lines. Encode line breaks as `\n`. The optional `textStyle` has the following fields.

| Field | Allowed values | Default |
| --- | --- | --- |
| `color`, `backgroundColor` | RGB `#RRGGBB` | `#ffffff`, `#000000` |
| `opacity`, `backgroundOpacity` | Integers 0–255 | 255, 0 |
| `shadow`, `seeThrough` | Booleans | true, false |
| `alignment` | `left`, `center`, `right` | `center` |
| `lineWidth` | Integer 1–1000 | 200 |
| `bold`, `italic` | Booleans | false, false |

## 5. Groups and bones

A node has `id` and complete local TRS. An optional `group` points to its parent, `kind` is `group` or `bone`, `pivot` defaults to `[0,0,0]`, and `length` defaults to 1 with a range of 0.01–32. The bone guide runs from the pivot along local +Y. Place the child at the joint and attach visible parts to give the bone geometry. Parent paths must exist and be acyclic. The server and bridge support deeply nested rigs.

## 6. Animations and keyframes

Clip names match `[a-z][a-z0-9_-]{0,47}`. Each clip needs `duration` in seconds (0.1–120), a Boolean `loop`, and a `tracks` object keyed by existing part or group IDs. Optional `interpolation` defaults to `linear`. Each included track needs at least one frame, with strictly increasing `time` within the clip duration and complete absolute local `position`, `rotation`, and `scale`. One game tick is 0.05 seconds.

Untracked nodes use the base pose. Tracked nodes hold the first TRS before the first key and the last TRS after the last key. Exact loop duration wraps to zero. Natural completion of a non-looping clip holds the last pose, while stop restores the base pose. The `parallel` flag can overlay tracks on the base clip.

### Interpolation and visibility

`linear` interpolates each numeric axis. `step` holds the current value until the next key. A frame's optional `interpolation` controls the interval from that frame and overrides the clip setting. A frame's optional Boolean `visible` applies discretely. Visibility stays at its last explicit value, initially true. To start hidden, add `visible:false` at time zero. A hidden ancestor hides its descendants. Animation and sound playback continue for hidden parts.

### Text events

Only a text part's tracks can use `text` and `textStyle`. Text content and discrete style fields switch at their event time. RGB channels and opacities interpolate linearly unless the interval is set to step. A style object fills omitted fields with protocol defaults. Include a complete style object when inheriting authored values is important.

### Sound events

An animation can have a `sounds` array. Each event specifies `time` within the clip and a namespaced `sound` key. Optional `volume` ranges from 0 to 4 and optional `pitch` from 0.5 to 2, both defaulting to 1. Custom sound keys must be defined in the player's resource pack.

## 7. Example files

- [Static cube](examples/simple_cube.json)
- [Public RGB colors and vanilla items](examples/ai_items.json)
- [Bone tags and animation triggers](examples/tag_demo.json)
- [Cape and hair collision](examples/bone_collision_demo.json)
- [Equipment and animation groups](examples/equipment_variants.json)

## 8. Validate and install

Check unique IDs, resolvable parents and tracks, positive sizes, clip lengths, increasing key times, and resource references. Put the JSON in `plugins/DisplayCustom/models/`, enable the needed client pack, run `/dc reload`, and inspect with `/dc modelinfo <model>`. Use `/dc spawn` for a placement and `/dc play <id> <clip> 1` to inspect its animation.

## 9. Compatibility

The plugin renders block, item, and text displays. Use the resource pack for custom Minecraft item geometry. Display Studio can solve IK while editing, and exported keyframes provide the rig motion in game. See the developer guide for command and integration details. [Developer guide](DEV_GUIDE.en.md)

## 10. Player binding and metadata

JSON v7 adds `info` and tags. All metadata fields are optional strings. Limits are 128 for `name`, 128 for `author`, 2,048 for `description`, 256 for `contact`, and 1,024 for `copyright`. Tabs and line breaks are allowed. Control characters and the Minecraft section-sign formatting code are invalid.

Use one anatomical tag per node from `body`, `head`, `arm`, `leg`, and `foot`. The outermost `head` node receives gaze rotation. For clip selection, use `stand`, `sit`, `walk`, `run`, `sneak`, `sneak_walk`, `climb`, `jump`, `fall`, `swim`, `fly`, or `sleep`. If two clips match, the first wins. The fallback chain includes `run → walk`, `sneak_walk → sneak → walk`, `fall → jump`, and finally `stand`, `idle`, or the base pose.

Bind with `/dc use <model> [player]` and remove with `/dc takeoff`. The model follows body yaw continuously. The player's movement supplies real jump height. For sleep, place the model at the foot of the bed and author the sleeping body extending along local −Z. The plugin disables head gaze in sleep.

## 11. Item actions and held-item sockets

JSON v8 adds `itemUse` on clips and `heldItem` on item parts. Use one socket per physical hand (`left` or `right`), omit a static `itemModel`, and parent the part to the matching limb.

```json
{"itemUse":{"state":"charge","items":["example:longbow","minecraft:bow","#bow"]}}
```

States are `hold`, `charge`, and `use`. A state and selector pair can bind to one clip. The order is custom item model ID, vanilla item ID, category, then wildcard `*`. Categories are `#sword`, `#spear`, `#axe`, `#trident`, `#mace`, `#shield`, `#pickaxe`, `#fishing_rod`, `#bow`, `#elytra`, `#crossbow`, and `#other`. The `use` state also recognizes `display_custom:default_swing` and `display_custom:default_interact`. These keys work with an empty hand. Use paired `left_` and `right_` bone names for handed mirroring.

## 12. Parallel clips, spears, and hurt reactions

JSON v9 adds `parallel`. Set true to control only the clip's tracks, or false for exclusive playback. Item clips default to parallel. A non-looping spear `charge` clip may specify `"timing":"kinetic"` in `itemUse`. Author three equal phases for aiming forward, lifting the spear upright, and lowering the tip. The plugin maps these phases to the weapon's active windows and stops when released or expired.

For a reaction to damage, use `"tags":["hurt"],"loop":false,"parallel":true`. Animate only the parts that need to react.

## 13. Bone swing physics

Set `physics` on a group or bone with JSON v10 or later. Place the pivot at the attachment point. The sampler applies rest-direction correction, inertia, and then contact resolution.

| Field | Range | Meaning |
| --- | --- | --- |
| `frequency` | 0.5–6 | Spring frequency in Hz |
| `damping` | 0.2–2 | Damping ratio |
| `response` | 0.1–45 | Target swing in degrees per block/second of movement |
| `maxAngle` | 1–45° | Per-axis limit on inertial swing |
| `fallResponse` | Optional 0–45, defaults to 0 | Additional upward swing in degrees for each block/second of descent |
| `gravity` | Optional 0–1, defaults to 0 | Strength of aligning local −Y with model-space down |
| `frontDrape` | Optional 0–1, defaults to 0 | Extra downward correction as the nearest ancestor with `look` tilts back, reduced on the shoulder side during a turn |

### Cloth and hair collision

JSON v15 can define a body group's `collider` as `{"center":[0,0,0],"size":[0.52,0.76,0.36]}`. The group and its ancestors must be free of swing physics. The full dimensions are 0.01–32 per axis. Affected bones set `physics.contact` with `targets` (unique collider group IDs), `points` (local probes), `margin` (0–1 model units in collider space), and `turnResponse` (0–45 degrees per radian/second). Provide at least one target and one probe. Place probes on nearby edges and tips. The solver can stop a swing on impact or adjust a penetrated pose within `maxAngle`. Geometry between probes can still overlap. [Collision fixture](examples/bone_collision_demo.json)

## 14. Emissive parts

JSON v11 supports `"emissive":true` in a part. It keeps that part bright in darkness. Surrounding blocks use normal world lighting.

## 15. Action menus

In JSON v12 an `actionMenu` specifies `mode` (`chest` by default or `dialog`), `title`, optional `description`, optional `initiallyHidden` node IDs, and `entries`. Chest `pageSize` is 1–45 and defaults to 45. Native dialogs scroll through the current level.

Text objects contain `text` and may specify RGB `color`, `bold`, `italic`, `underlined`, and `strikethrough`. Entries use `label` with optional `description`, `icon`, and `when`. Conditions can check an `animation`, a `visible` target, and `modelVisible`. When all supplied conditions match, `activeLabel` and `activeDescription` can override the displayed text. Chest icons accept material, `itemModel`, and `glint`. Native dialog icons use atlas and sprite keys.

A submenu has its own `entries`. Buttons execute their `events` in array order. `play` accepts a clip or group and optional speed from 0.05 to 20. `stop` clears the action. `show`, `hide`, and `toggle` accept an optional node ID and otherwise act on the entire model. `outfit` takes `show` and `hide` node lists. Groups affect their descendants. [Menu example](../src/main/resources/models/creeper_girl.json)

## 16. Custom blocks

JSON v13 supports a top-level `block` object.

| Field | Default | Purpose |
| --- | --- | --- |
| `collision` | true | Use a single barrier for fixed-block collision |
| `breakTicks` | 20 | Survival mining time from 0 to 12,000 ticks |
| `blastResistance` | 6 | Nonnegative blast resistance |
| `itemMaterial` | `PAPER` | Placement item's Bukkit carrier |
| `itemModel` | `display_custom:block_items/default` | Placement item's resource key |
| `interactAnimation` | Omitted | Clip or group used on right-click |

Custom block transforms allow larger positions and scales. The fixed collision or interaction cell still occupies one block. Put the model's feet at Y = 0 and center the base on X/Z. [Block example](../src/main/resources/models/block_example.json)

## 17. Equipment appearances and animation groups

JSON v14 adds `equipmentAppearance` and `animationGroups`. An appearance rule selects `left`, `right`, `head`, `chest`, `legs`, or `feet` and matches `items` using the item selector order. Default state is `equipped`. Hand rules may use `state:"using"`. A rule can replace a hand socket's visual `item`, or `show` and `hide` target nodes. Nodes in any show list start hidden. When multiple slots apply, hide takes precedence. Animation and menu visibility can hide a revealed node.

An animation group contains `mode` (`sequence` or `random`), an `animations` array, and an optional `trigger` clip. Put state or item bindings on the trigger. Sequential selection is per instance and wraps to the start. Random selection can repeat a member. Sustained actions keep their current member. Invoke a group ID directly from a menu, command, or API. [Equipment and attack example](examples/equipment_variants.json)

## 18. Hidden tags and movement bases

JSON v15 adds the `hidden` tag to parts, groups, and bones. It hides the target and descendants through animation, equipment, and menu updates.

Set `block.movementBase` to `shulker` or `sulfur_cube`. Re-place the model to change the base type. Use `/dc block move <id> X Y Z [facing]` in the same loaded world. A collidable shulker uses native collision and can move under piston force. Setting `sulfurPhysics:true` lets a sulfur cube move and bounce under impact, with displays and interactions following it. Sneak and left-click to mine physics-enabled sulfur cube blocks. Spear hits leave both base types intact. [Test procedure](examples/visibility-movement-test.en.md)

## 19. Independent gaze tracking

JSON v15 supports a `look` block on groups or bones. Supply all six fields. `yawScale` and `pitchScale` are 0–1, `maxYaw` is 0–180°, `maxUp` and `maxDown` are 0–90°, and `lift` is 0–4. The sampler scales and clamps the gaze angles. Existing animated pitch uses part of the available angular range. Lift is `lift × abs(sin(pitch))` along the parent's local Y axis.

An independent node retains ancestor transforms, animation, and physics. Its own `look` configuration determines the gaze overlay. The ordinary descendants of that node inherit its resulting pose.
