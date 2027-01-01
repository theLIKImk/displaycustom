# YSM maid redesign, revision 3

[简体中文](deepseek_ysm-v3-changes.md) | English

Revision dated 2026-11-17, based on five annotated references.

- Shortened the chin, retained a small patch of skin under the mouth, lowered the head joint by 0.12 blocks, and added a neck connector that rotates with the head. The neck itself remains 0.13 blocks long.
- Reduced the mouth to a small pink shape and retained the existing pixel dimensions for the eyes and eyebrows.
- Extended the upper sleeve to the elbow and added a cover around the forearm pivot. The volumes overlap to reduce gaps during bending.
- Added inner side hair and three outer locks to cover the exposed scalp. The ear fins and front locks remain part of the design.
- Split the white chest fabric into three layers and moved the buttons forward.
- Completed the forefoot soles and recalculated ankle rotations against their parent bones. The front soles and heels share a plane in standing, walking, running, and both sneak states.

The model ID is `deepseek_ysm`. The revision contains 844 parts, 21 nodes, 26 colors, and 12 animations. It uses the shared 4,096-color resource library. At the time, it required the 1,024-part server build.

Validation covered resource closure, JSON round trips, loop endpoints, sole placement and alignment, elbow coverage, and the chin-to-neck connection. All 4,800 server matrix samples passed. Detailed results are in the model package's `verification.json`. Minecraft client testing was pending for this revision.

GPT Image supplied an explanatory chin and neck illustration. The `preview` directory in the complete package contains renders from the model itself. The old workspace model was backed up under `models/deepseek_ysm-before-joints-v3/`.
