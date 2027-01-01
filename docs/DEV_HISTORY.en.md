# Display Custom development history

[简体中文](DEV_HISTORY.md) | English

Version numbers in early rows refer to the development series. See the server guide for current commands and the technical reference for runtime behavior. [Server guide](DEV_GUIDE.en.md) · [Technical reference](TECHNICAL.en.md)

| Stage | Development |
| --- | --- |
| 0.2–0.3 | Replaced multicolor material tests with a shared RGB resource pack. Legacy `color` values migrated on import, and 0.3.1 removed `/dc colors` |
| 0.4 / JSON v2 | Added native item and text displays and drag or wheel controls for numeric fields |
| 0.5–0.5.1 / JSON v3 | Added per-element timelines, groups, sound events, and multiple model tabs. Follow-up work fixed multiselect dragging and preserved key times when clip duration changed |
| 0.6 / JSON v4 | Added text colors, backgrounds, opacity, shadows, and layout |
| 0.7 / JSON v5 | Added nested rigs, pivots, CCD IK, text keyframes, pack previews, and Minecraft tick timing. Playback took a named clip and speed |
| 0.8–0.9 / JSON v6 | Added keyframed visibility, inherited hiding, and step transitions. Added combined transform tools and direct bone or IK manipulation |
| 0.10 / JSON v7 | Added model metadata, separate body and head facing, player bindings, and state tags, followed by climbing, separate sneak states, and bed-relative placement |
| 0.11.0–0.11.1 | Added transitions, persistence, finer permissions, placement budgets, nameplates, debug overlays, and binding to an online target player |
| JSON v8 | Moved item actions to model `itemUse` rules. Added sockets for both hands, death animations, and rule editing |
| JSON v9 / plugin 0.11.2 | Added parallel and exclusive layers, three-phase spear timing, and layer-aware debug reporting |
| JSON v10 | Moved sampling to a background worker with placement budgets and distance suspension. Added bone swing, including independent hair roots and tips in `whale_girl` |
| JSON v11 | Added emissive parts |
| JSON v12 | Added nested action menus with text, icons, conditional labels, playback, visibility, and outfit events |
| 0.2.1 / JSON v15 | Added GGUI selection, the hidden tag, native shulker collision, piston movement, and sulfur cube motion. Resource pack v1.1 supports the full 24-bit color space |
| 0.2.2 / JSON v15 | Removed `/dc itemtest` and its permission. Added colored command help, version and about commands, Traditional Chinese, persisted debug toggles, independent gaze, and cloth and hair motion |
| 0.2.3 / JSON v15 | Removed file size and model collection quotas. Added `gravity` and `frontDrape` for bone physics |

[0.2.3 release](https://github.com/theLIKImk/displaycustom/releases/tag/v0.2.3) · [0.2.2 release](https://github.com/theLIKImk/displaycustom/releases/tag/v0.2.2)

## Menu pagination

Chest menus use `pageSize` and default to 45 entries per page. Native dialogs expose all entries in a level with client scrolling. Both support going back one level. Creeper Girl became the action-menu example in 0.2, with a performance animation, condition-dependent text, and a backpack toggle. [Model](../src/main/resources/models/creeper_girl.json)

## Rendering and binding fixes

- Player bindings use invisibility flags to retain hit detection. Per-viewer equipment overrides preserve the local player's self-view.
- Nameplates derive their height from actual visible display transforms, including item and text displays. Sneaking hides the label. Debug text updates when it changes, with layout refreshed every ten ticks.
- Facial rendering checks follow item definitions through model references and atlas PNGs. Minecraft's 180° ItemDisplay Y rotation is compensated in the resource. The editor keeps its corresponding rotation on a child matrix.
- The editor exposes existing item rules in the item-use overview. Renaming a clip leaves its model-defined selectors attached.

## Character models

The `deepseek_ysm` appearance went through revisions to the bangs, eyes, back hair, ear fins, braid, chin, neck, elbows, fabric, and soles. Revision 3 has 844 parts, 21 nodes, 26 colors, and 12 animations. The separate v9 `deepseek_maid_player` binding model includes state, sleep, attack, death, and spear animations, with 130 parts, 19 nodes, 32 clips, and 18 item rules. [Revision 3 notes](../models/deepseek_ysm-v3-changes.en.md)

## 0.2.2 cape and hair

The hair root follows the head pivot, and the tips swing around the root while checking torso collision. Turn response uses the shortest change in world-facing angle. `fallResponse` raises the hair and cape during descent, then settles them. Placement movement can drive the effect too. The recorded checks passed 91 Java and 79 editor tests. The editor's motion test covers turning, falling, and settling. [Fixture](examples/bone_collision_demo.json)

## 0.2.3 collection limits and hair drape

Removed the JSON file size limit and limits on parts, groups, bones, clips, sounds, frames, instances, display entities, and menu collections. The per-tick scheduler remains in use. Loading and sampling were exercised with files over 2 MiB and 4,096 nested bones.

The `aoi_pixel` model exercised `gravity` and `frontDrape` with segmented locks and skirt pleats. It contained 246 parts and 62 bones, of which 48 used spring motion. Offline comparisons covered 1,968 ordinary and 15,990 physics pose matrices. Hair root drift across 405 head poses was below 0.000001 blocks. The recorded results are from offline checks. [Physics parameters](AI_MODEL_SPEC.en.md#13-bone-swing-physics)
