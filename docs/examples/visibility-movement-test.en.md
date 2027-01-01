# Visibility and movement-base test

[简体中文](visibility-movement-test.md) | English

Both fixtures use the same animation and vanilla materials. The shulker platform has a purple border. The sulfur cube platform has an orange border. [Shulker fixture](visibility_shulker_test.json) · [Sulfur cube fixture](visibility_sulfur_test.json)

1. Put both JSON files in `plugins/DisplayCustom/models/` and run `/dc reload`. In Display Studio, import either file and select `visibility_check`.
2. Clear a space in front of you, place the platforms, and note both instance IDs.

   ```mcfunction
   /dc block setblock ~2 ~ ~4 visibility_shulker_test north
   /dc block setblock ~-2 ~ ~4 visibility_sulfur_test north
   ```

3. Right-click the center of a platform or run `/dc play <instance-id> visibility_check 1`.

   | Time in the loop | Cyan part | Yellow two-part group | Magenta hidden part and red descendants of the hidden group |
   | --- | --- | --- | --- |
   | 0–1 s | Visible | Hidden | Hidden |
   | 1–2 s | Hidden | Both parts visible | Hidden |
   | 2–3 s | Visible | Both parts visible | Hidden |
   | 3–4 s | Hidden | Hidden | Hidden |

4. From the same position, run `/dc block move <shulker-id> ~2 ~ ~7` and `/dc block move <sulfur-id> ~-2 ~ ~7`. The model, lamps, labels, and click area should move together. Verify playback with the original IDs and check the coordinates and facing after restarting.
5. Walk onto and off the shulker platform. Hit each base with a spear and check that the instance survives. With sulfur cube physics enabled, push the base to test bouncing and sneak while left-clicking to mine it.
6. Push the shulker platform with a piston from the side and leave one empty block for it to move into. Check the visuals and click target after the push. Wait two seconds before restarting to verify persistence.

In Display Studio, clear the magenta part's `hidden` tag to test its visibility keyframes. Clear the tag on `hidden_parent` to reveal the red part.
