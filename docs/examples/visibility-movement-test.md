# 显隐与移动底座测试

简体中文 | [English](visibility-movement-test.en.md)

两个模型使用相同的测试动画。紫色底边对应[潜影贝底座](visibility_shulker_test.json)，橙色底边对应[硫方怪底座](visibility_sulfur_test.json)。台面和文字使用原版材质。

1. 将两个 JSON 放进 `plugins/DisplayCustom/models/`，执行 `/dc reload`。也可直接将 JSON 导入网页编辑器，在时间轴中选择 `visibility_check`。
2. 在游戏内面前预留空地，执行下列命令。记下各自返回的实例 ID。

   ```mcfunction
   /dc block setblock ~2 ~ ~4 visibility_shulker_test north
   /dc block setblock ~-2 ~ ~4 visibility_sulfur_test north
   ```

3. 右键平台中央，或执行 `/dc play <实例ID> visibility_check 1`。四秒循环的预期结果如下。

   | 动画时间 | 青色单部件 | 黄色双部件组 | 带隐藏标签的品红部件与红色组后代 |
   | --- | --- | --- | --- |
   | 0–1 秒 | 显示 | 隐藏 | 隐藏 |
   | 1–2 秒 | 隐藏 | 显示，两块一起出现 | 隐藏 |
   | 2–3 秒 | 显示 | 显示 | 隐藏 |
   | 3–4 秒 | 隐藏 | 隐藏 | 隐藏 |

4. 站在原处，执行 `/dc block move <潜影贝实例ID> ~2 ~ ~7` 和 `/dc block move <硫方怪实例ID> ~-2 ~ ~7`。台面、灯、文字和右键区域应一起移动，原实例 ID 仍可用于播放动画。重启后检查新落点和朝向。
5. 跳到潜影贝底座上，检查是否可以走动和走下边缘。分别用长矛戳两个底座，确认实例还在。启用物理的硫方怪受到推动后，可观察它碰墙或落地时是否反弹。用潜行加普通左键可以挖掘启用了物理的硫方怪。
6. 从侧面用活塞推潜影贝底座，给推进方向留一格空位。可见模型和点击目标应一起移到新位置。等两秒后重启，检查实例是否在新位置恢复。

在网页编辑器中取消品红部件的「不显示」，即可确认它的显示关键帧会生效。红色部件自身没有隐藏标签，取消其祖先组 `hidden_parent` 的「不显示」即可看到它。
