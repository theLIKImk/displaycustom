# Blender bridge 0.1.1

[简体中文](blender-bridge.md) | English

Historical guide for Blender 4.5 LTS, tested with 4.5.3 LTS. The add-on exports Display Custom JSON v1 cuboids. Current server builds are documented in the project README. [Build instructions](../README.en.md#build-from-source)

## Install and export

1. Open **Edit → Preferences → Add-ons**. Choose **Install from Disk**, select `display-custom-blender-0.1.1.zip`, and enable **Display Custom Bridge**.
2. Press **N** in the 3D Viewport and open the **Display Custom** tab. Add a cuboid or import a compatible v1 JSON file. Imported objects use YZX rotation mode for the axis conversion.
3. Set the model name and edit the scene. Run **Validate + audit animation**, then **Export JSON**. Name the file after the model ID.
4. Put the file in `plugins/DisplayCustom/models/`, run `/dc reload`, then test with `/dc spawn <model>` and `/dc play <id> <clip> 1`. Use the historical public color pack if the model references its palette.

## Parts and materials

Use **Add cuboid part** or **Mark selected cuboids** to mark meshes for export. Each part is an axis-aligned cuboid in its local space with eight vertices and six quad faces. Assign a unique **Part ID**. The optional export collection filters marked objects, including subcollections. The exporter uses the geometry center and supports rigid movement through parents and constraints.

**Public color** sets a `display_custom:colors/…` resource reference. **Item model key** accepts an existing resource definition. **Fallback block** sets the displayed material for block parts and the approximate preview color for referenced items. The bridge previews third-party item geometry as a box. Custom shaders, per-face textures, arbitrary meshes, skinned geometry, shape keys, native items, and text require other workflows.

## Clips and baked transforms

Use **Add timeline as clip** to add named frame ranges and set looping. Export uses **Base pose frame** and computes duration as `(end − start) / (FPS / FPS Base)`. The dependency graph supplies active Action, NLA, parent, and constraint motion. Bézier animation is baked into linear TRS tracks.

Initial bake rate defaults to 10 Hz. The exporter adds midpoint samples when needed, up to 128 samples per clip in this historical bridge. It simplifies flat and linear tracks, then audits the eight cube corners with a default tolerance of 0.005 blocks. Export stops if it cannot pass. Imported clips occupy separate timeline ranges. Legacy sinusoidal fields are preserved as data.

| Property | Convention |
| --- | --- |
| Units | One Blender unit equals one Minecraft block |
| Axes | Blender `(x,y,z)` maps to Minecraft `(x,z,-y)`. Blender −Y points forward |
| Rotation | Server matrix `Rx × Ry × Rz`, imported with Blender YZX channel mapping |
| Origin | An optional Empty establishes the export frame at the base pose, with unit positive scale and zero shear |
| Hierarchy | Parent motion is baked into local TRS. JSON v1 exports a flat list of parts |
| Color | Resource references are exported as `itemModel` |

Export writes `<model>.consistency.json` with the coordinate convention, sample counts, and maximum measured corner errors. These measurements cover discrete samples and midpoints. Minecraft's network interpolation and renderer affect visual comparisons.

## Historical development checks

The workspace used `node scripts/build-blender-addon.mjs` to package the add-on and a factory-startup Blender process to run `scripts/test-blender-bridge.py`. Subsequent Java and editor tests compared sample corners across Blender, JOML, and Three.js and covered import/export, combined rotations, parented geometry, constraints, Bézier baking, and rejection of unsupported inputs.
