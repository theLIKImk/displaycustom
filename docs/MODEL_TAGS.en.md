# Blockbench model and animation tags

[简体中文](MODEL_TAGS.md) | English

Use Blockbench 5.x with Display Custom Bridge. The screenshots show the Simplified Chinese UI of Blockbench 5.2.2. The same controls appear in the English UI.

## 1. Install the bridge and open the example

1. Load `display_custom_bridge.js` under **File → Plugins → Load Plugin from File**. [Download the bridge](https://github.com/theLIKImk/displaycustom/releases/latest)
2. Choose **File → Import → Import Display Custom JSON** and open the example. For a new project, choose **Display Custom** and set the model ID in **Edit → Display Custom Properties**. Use 1–48 lowercase letters, digits, underscores, or hyphens. [Example model](examples/tag_demo.json)

![Import Display Custom JSON](images/blockbench/00-import-menu.png)

## 2. Build the rig and assign part tags

Use 16 Blockbench units per block, +Y up, +Z forward, and Y = 0 at the feet. Create groups in the Outliner for bones. Put the head pivot at the neck and limb pivots at their joints. Use unique IDs and the character's own left and right for prefixes such as `left_forearm`. Move an imported part via its wrapper bone and resize its cube symmetrically around the wrapper origin.

Select the head group alone and open the node properties. Add the field below to the existing object. Attach the face, hair, and accessories underneath it.

![Head group selected](images/blockbench/01-head-outliner.png)

![Head tag in group properties](images/blockbench/02-head-tag.png)

```json
{"tags":["head"]}
```

| Part tag | Node |
| --- | --- |
| `body` | Torso or model root |
| `head` | Head group that follows player gaze |
| `arm` | Upper arm or forearm |
| `leg` | Leg |
| `foot` | Foot |

A node accepts one anatomical tag and can also use `hidden` in JSON v15. Typical part properties include `{"type":"block","material":"CYAN_CONCRETE"}`, `{"type":"item","itemMaterial":"PAPER","itemModel":"display_custom:colors/ff0000"}`, and `{"type":"text","text":"Hello"}`. Enable matching resource packs in Minecraft.

## 3. Set animation tags

In Animate mode, select a bone in the Outliner and keyframe local position, rotation, or scale. Use Linear or Step interpolation. Time is in seconds, with 0.05 seconds per Minecraft tick. Set duration and looping in the clip settings. Put `{"tags":["walk"]}` in the clip's animation rules. If multiple clips share a tag, the first matching clip in the model wins.

![Animation timeline with bone tracks](images/blockbench/03-animation-timeline.png)

| Tags | Player state |
| --- | --- |
| `stand`, `walk`, `run` | Standing, walking, sprinting |
| `sneak`, `sneak_walk` | Sneaking in place or moving |
| `sit`, `climb` | Riding or climbing |
| `jump`, `fall` | Rising or falling |
| `swim`, `fly`, `sleep` | Swimming, flying or gliding, sleeping |

A single-play clip named `death` plays when the bound player dies. State priorities and fallback names are documented in the model reference. [Player binding](AI_MODEL_SPEC.en.md#10-player-binding-and-metadata)

## 4. Create a hurt expression

Make eye and mouth bones under the head. Create a short one-shot clip such as `hit_face` and give it `{"tags":["hurt"],"parallel":true}`. Use just the `hurt` tag. Key only the affected face bones and select step interpolation for instant changes. Display Studio can author visibility and text keyframes that the bridge preserves.

![Hurt animation rules](images/blockbench/04-hurt-rule.png)

## 5. Create item sockets and actions

Create an item part on the right hand with `{"type":"item","heldItem":"right"}`. Repeat with `"left"` for the other hand if needed. Use one socket per side and omit a static `itemModel`. Adjust the socket's position, rotation, and scale and check both hands in Minecraft.

![Held item socket and crossbow trigger](images/blockbench/06-item-rule.png)

```json
{
  "parallel": true,
  "itemUse": {"state":"use","items":["#sword","my_pack:steel_sabre"]}
}
```

Use `hold` for aiming while holding a crossbow, `charge` for drawing a bow or raising a shield, and `use` for one-shot actions. For a spear, use `charge` with `"#spear"` and `"timing":"kinetic"` on a non-looping clip. Build the track for the right-hand motion and use paired `left_` and `right_` names for mirroring. [Full selector reference](AI_MODEL_SPEC.en.md#11-item-actions-and-held-item-sockets)

## 6. Export and test

Save the editable `.bbmodel` and export **Display Custom JSON** from the File menu. Copy the export to `plugins/DisplayCustom/models/`, enable its resource pack, and run `/dc reload`. Use `/dc modelinfo <model>` to check bindings and tags. Test live with `/dc use <model>` and `/dc showmemodel`, or use `/dc spawn <model>` followed by `/dc play <id> <clip> 1`.

![Export Display Custom JSON](images/blockbench/05-export-menu.png)

## 7. Add bone physics

Place the bone's pivot at the joint where the hair or cloth attaches and set the node properties. The example below exports as JSON v10.

```json
{"physics":{"frequency":2.5,"damping":0.7,"response":4,"maxAngle":15}}
```

Preview the result using **Swing Physics → Test Swing** in Display Studio. The `whale_girl` example assigns its hair roots and tips separately. [Parameters and collision](AI_MODEL_SPEC.en.md#13-bone-swing-physics)
