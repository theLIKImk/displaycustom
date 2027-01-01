# Blockbench Bridge

[简体中文](blockbench-bridge.md) | English

Use `display_custom_bridge.js` with Blockbench 5.x. The bridge bundled with Display Custom 0.2.3 reads and writes model JSON v1–v15. [Download](https://github.com/theLIKImk/displaycustom/releases/tag/v0.2.3)

## Installation and workflow

1. Open **File → Plugins**, choose **Load Plugin from File**, and select `display_custom_bridge.js`.
2. Under **File → Import**, choose **Import Display Custom JSON**. To create a model, select **Display Custom** on the new-project screen.
3. Use Edit mode to position cubes and bones. Use Animate mode to keyframe position, rotation, and scale. Minecraft uses +Y up and +Z forward. Each block equals 16 Blockbench units.
4. Open **Edit → Display Custom Properties** to edit model metadata, the selected node, or animation rules. Node and animation JSON can include `itemModel`, `heldItem`, tags, `itemUse`, `parallel`, and sound events. The same dialog provides JSON fields for action menus, equipment appearances, animation groups, and custom blocks.
5. Save the editable `.bbmodel` project. Choose **Export Display Custom JSON** from the File menu, put the JSON in `plugins/DisplayCustom/models/`, and run `/dc reload`. The model ID uses 1–48 lowercase letters, digits, underscores, or hyphens.

Imported parts have a dedicated wrapper bone and a preview cube. Move or rotate the wrapper. Resize the cube symmetrically about the wrapper origin. Use regular bone groups for added children. The bridge preserves text and visibility keyframes imported from JSON. Use the per-element timeline in Display Studio to author those events.

## Animation and preview

Bone groups use a default scale of `[1,1,1]`. Animation can change scale. Export supports local XYZ Euler angles and numeric tracks with linear or step interpolation. Bake Bézier curves, constraints, expressions, IK, and global rotations into supported tracks before export. A track interval uses a consistent interpolation mode across channels.

Blockbench approximates public colors and blocks. Custom items, text, and held-item sockets use preview boxes. The exported JSON retains resource keys. Package arbitrary textures as Minecraft resources and enable them in the client.

Add `physics` to a group or bone in **Display Custom Properties** to enable swing. The bridge preserves `look`, `collider`, `gravity`, and `frontDrape` through import and export. Preview the runtime effects in Display Studio or Minecraft. [Model field reference](AI_MODEL_SPEC.en.md#13-bone-swing-physics)

Run `node scripts/build-blockbench-plugin.mjs` to build the JavaScript plugin and ZIP. Run `node scripts/test-blockbench-bridge.mjs` to check round trips and poses.
