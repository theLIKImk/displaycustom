# Blender 编辑器桥接插件 0.1.1

简体中文 | [English](blender-bridge.en.md)

这是历史版本的使用说明。当前仓库的构建入口见 [仓库说明](../README.md#从源码构建)。

适用 Blender **4.5 LTS**，本机使用 **4.5.3 LTS** 实测。服务端当前使用 Display Custom **0.4.0**（该桥接导出的 v1 也兼容 0.3.1） / Paper 26.3。
这是 Blender 的导入/导出 Add-on，不是新的 Minecraft 服务端插件。

## 安装与使用

1. 打开 Blender，进入 **编辑 Edit → 偏好设置 Preferences → 插件 Add-ons**。
2. 在插件页右上菜单选择 **Install from Disk / 从磁盘安装**，选择 `display-custom-blender-0.1.1.zip`，不要先解压。
3. 搜索并启用 **Display Custom Bridge**。
4. 在 3D 视图按 **N**，打开侧栏中的 **Display Custom**。
5. 点击 **Add cuboid part** 创建部件，或点击 **Import JSON** 打开可兼容的 v1 模型。
6. 使用 Blender 的移动、旋转、缩放、时间轴和关键帧工具编辑。导入模型使用 **YZX** 旋转模式，这是为了匹配服务端的旋转矩阵，不要为方便显示随意改成另一种模式。
7. 点击 **Validate + audit animation** 检查模型和动画。通过后点击 **Export JSON**。
8. 文件名必须与 Model name 一致。例如模型名 `my_model` 必须导出为 `my_model.json`。
9. JSON 放入服务器 `plugins/DisplayCustom/models/`，执行 `/dc reload` 后重新生成：

```text
/dc spawn my_model
/dc play <返回的实例ID> <动画名> 1
```

使用公共颜色时仍需客户端启用 `display-custom-colors-0.3.0.zip`。不用重新生成颜色包。

## 从自己的模型开始

- **Add cuboid part**：创建 1 单位的长方体部件，并加入当前导出集合。
- **Mark selected cuboids**：将选中的长方体网格标记为部件；已有导出集合时也会链接到该集合。
- **Export this cuboid**：控制对象是否作为部件导出。
- **Part ID**：稳定的部件标识。模型内必须唯一，允许英文、数字、下划线、短横线。
- **Public color**：选择已有命名颜色，写入 `display_custom:colors/...` 引用。
- **Item model key**：手动输入公共颜色或第三方资源键。不设置时使用方块展示。
- **Fallback block**：资源模型缺失或第三方几何未加载时，Blender 的近似预览材质；方块模式则对应实际方块。
- **Export collection**：只导出这个集合及其子集合中被标记的网格。留空时使用场景内所有已标记网格。

每个对象须为一个局部轴对齐长方体：8 个顶点、6 个四边形面。可自由移动、旋转、缩放对象。
可修改网格的尺寸、移动对象原点，也可使用父级和约束驱动刚性运动；导出时会计算实际可见中心，而非盲目使用对象原点。
复杂方块风格模型可拆成多个长方体对象，不要求把它们合并为一个网格。

选颜色会为该部件生成单色材质作为预览。若对象使用共享网格数据，会先复制网格，避免给一个部件换色时连带改变另一个部件。
已有复杂 Shader、贴图和逐面材质不会转换为 Minecraft 材质。当前支持 4096 色库及已有资源引用，不从 Blender 生成任意网格资源包。
第三方 `itemModel` 的真实几何也暂不加载，Blender 中使用长方体近似。

## 动画片段

在 Blender 中按正常方式给对象插入位置、旋转、缩放关键帧。
面板点击 **Add timeline as clip**，将当前时间线的起止范围加入动画列表；可修改名称、Start frame、End frame 和 Loop。
多个片段可以放在时间线的不同区间，由列表分别导出；列表名称对应 `/dc play <ID> <动画名>`。

- 基础姿态来自 **Base pose frame**，不是导出时恰好停留的帧。
- 动画秒数为 `(结束帧 - 开始帧) / (FPS / FPS Base)`，正确处理非整数 FPS。
- 当前场景中启用的 Action、NLA 和约束最终都会通过依赖图求值后采样；不会自动把未激活的 Action 当作独立片段。
- 贝塞尔曲线会烘焙成服务端支持的线性 TRS 轨道。
- **Initial bake rate** 默认 10 Hz。误差过大时自动增加中点，最多 128 个采样点/片段；静止或线性轨道会简化，再检查简化后的误差。
- **Audit tolerance** 默认 0.005 方块，比较变换后立方体八个角的位置。
- 如果在限制内不能通过检查，会中止导出并给出原因，而不是悄悄降低精度。可拆分片段、简化运动或调整容差。
- JSON 导入时将片段安排到不同时间线区间，使用线性关键帧；片段外时间不属于该动画。
- 旧版正弦 `swing`、`phase` 只保留数据，不在 Blender 中自动播放；关键帧动画可正常预览和往返。

## 一致性约定

| 项目 | 约定 |
| --- | --- |
| 单位 | **1 Blender Unit = 1 Minecraft 方块**，不根据 Scene Unit Scale 隐式缩放 |
| 坐标 | Blender `(x,y,z)` → Minecraft `(x,z,-y)` |
| 朝向 | Blender **-Y** → Minecraft **+Z**；Blender Z 为高度 |
| 旋转 | 服务端矩阵 `Rx × Ry × Rz`；导入 Blender 使用对应的 **YZX** 参数映射 |
| 部件位置 | 可见长方体中心，允许对象原点偏离中心 |
| 父子关系 | 导出为烘焙后的绝对局部姿态，不在 JSON 中保存父子结构 |
| 原点锚点 | 可选 Empty；使用基础姿态帧的矩阵固定导出坐标系，必须单位正缩放、无剪切 |
| 颜色 | 仅导出 `itemModel` 资源引用，不导出 `color` 参数 |
| 文件 | JSON v1，与网页编辑器及现有 0.3.1 插件兼容 |

Blender 界面显示的欧拉角不必与 JSON 的三个数相同，真正比较的是变换后的坐标。
父级或锚点存在动画时，锚点的参考矩阵固定，实际运动仍会烘焙进部件轨道。
旋转超过 JSON 的 ±360 度、剪切、负缩放、蒙皮变形、Shape Keys、任意非长方体网格均会报错。
骨骼父级可驱动刚性部件，但 Armature 修改器造成的顶点变形不支持。

导出会在旁边生成 `<模型名>.consistency.json`，记录坐标约定、采样数和检查到的最大角点误差。
这是**离散采样及中点检查**，不是所有连续时刻的数学误差证明；高频驱动器仍应谨慎使用。
游戏中还有服务端 2 tick 同步、客户端插值和网络延迟，不能保证每一帧与 Blender 完全重合。
不同渲染器的灯光、阴影和色调也有差别；本插件统一几何、时间及资源引用，不承诺截图逐像素一致。

## 开发验证

生成安装包：`node scripts/build-blender-addon.mjs`。

本机后台测试：

```powershell
& 'C:\Program Files\Blender Foundation\Blender 4.5\blender.exe' --background --factory-startup --python-exit-code 1 --python scripts/test-blender-bridge.py
```

仅在独立的 factory-startup 后台进程中构造测试场景，不操作你正在编辑的 Blender 文件。
测试会生成跨运行时样本；随后运行 `npm test`（editor 目录）和 `mvn test`，检查 Blender 世界坐标与 Three.js、JOML 的实际角点一致。
测试包含组合旋转、偏移原点、父级、约束和贝塞尔烘焙、JSON 往返、共享网格换色隔离、不支持情况的拒绝。

0.1.1 明确拒绝网页新增的 JSON v2 原版物品/文字，避免旧桥接忽略类型后导出成方块。请在网页编辑器处理这类模型。
