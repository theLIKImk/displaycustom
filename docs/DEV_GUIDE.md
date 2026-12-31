# Display Custom 开发手册

适用插件 **0.2.2**、网页编辑器 **0.11.1**、Paper **26.3**、Java **25**。支持模型 JSON **v1–v15**。本文汇总当前行为，旧版本细节与实现依据见文末。

## 安装、验证与构建

1. 停服，移出旧版 Display Custom JAR，安装 `display-custom-0.2.2.jar` 后重启。
2. 将 `<name>.json` 放进 `plugins/DisplayCustom/models/` 或任意层级的子文件夹。模型 ID 仍为文件名，例如 `models/角色/creeper_girl.json` 使用 `creeper_girl`。所有文件夹中的 ID 必须唯一。客户端手动启用对应资源包，资源预览则在编辑器内单独导入 ZIP。
3. 执行 `/dc reload`，确认输出包含 `自定义展示实体 0.2.2 · JSON v1–15`。已有实例持有旧定义，重新生成或绑定后才能看到改动。
4. 用 `/dc modelinfo <模型名>` 核对动画、标签、物品规则和握点。用 `/dc spawn <模型名>` 测试放置动画，或用 `/dc use <模型名>` 测试玩家状态。

服务端启动时安装内置范例 `pelican_bicycle`、`testdoll` 和 `whale_girl`。`/dc spawn` 默认生成鹈鹕骑车，展示实体采用客户端环境光。升级时，与旧版原件一致的范例会移到插件数据目录的 `retired-examples/`，管理员修改过的文件继续留在 `models/`。

启动和 `/dc reload` 均会扫描模型目录的子文件夹。加载失败会报告相对于 `models/` 的文件路径。同名文件发生冲突时，重载会保留该 ID 上一次成功加载的定义。移动内置范例到子文件夹后，重启会识别该文件。

源码构建见 [仓库说明](../README.md#从源码构建)。

也可用 Blockbench 编辑骨骼和关键帧，并保存 `.bbmodel` 工程。构建会把桥接插件加入测试包。[Blockbench 安装与导出说明](blockbench-bridge.md)。

## 命令与权限

`/dc ui playerModelList` 打开 GGUI 玩家模型选择窗体。当前构建搭配 DisplayCustomGGUI 0.0.2。界面每页显示六个可绑定模型，准星对准卡片可查看左侧信息，左键点击卡片可查看完整资料。准星对准页码条后使用滚轮或点击两端分页。点击「使用」按原绑定流程保存，点击标题栏右上角的叉关闭。

查看界面使用 `displaycustom.ui`（默认所有玩家），绑定另需 `displaycustom.use`。模型缩略图显示基础姿态。复杂模型会在缩略图中省略部分细节，客户端仍需加载模型使用的资源包。

以下权限省略统一前缀 `displaycustom.`。默认开放 `info`、`ui` 和 `menu`。其他命令需 OP 或相应权限。

`/dc help` 按当前权限列出命令。可用 `/dc help <分类>` 单独查看 `info`、`player`、`models`、`blocks` 或 `admin`。游戏聊天中的分类可点击跳转，命令可点击填入输入框。青色为命令，白色为参数，灰色为说明。

| 命令 | 权限 | 行为 |
| --- | --- | --- |
| `/dc help [分类]`、`version`、`about`、`pack`、`list`、`modelinfo <模型名>` | `info` | 帮助、版本与项目信息、资源包说明、实例与模型信息 |
| `/dc spawn [模型名]` | `spawn` | 在玩家位置按身体水平朝向生成 |
| `/dc block setblock X Y Z <模型ID> <朝向>`、`/dc block give <模型ID> <数量>[组件]` | `block` | 默认 OP。直接放置自定义方块，或给予可右键放置的物品 |
| `/dc block move <实例ID> X Y Z [朝向]` | `block` | 移动配置了隐形底座的方块到同一世界的已加载空方格 |
| `/dc use <模型名> [玩家]` | `use`；指定玩家再需 `use.others` | 绑定自己或在线玩家。控制台必须指定完整玩家名 |
| `/dc takeoff`、`/dc showmemodel` | `use` | 卸载自身模型或切换自见模式 |
| `/dc play <实例ID> <动画名> <倍速>`、`/dc stop <实例ID>` | `play` / `stop` | 手动播放或停止放置实例。倍速 0.05–20 |
| `/dc remove <实例ID>`、`/dc clear` | `remove` / `clear` | 删除指定实例或全部模型、绑定记录 |
| `/dc reload` | `reload` | 重载模型、配置和语言文件 |
| `/dc debug playerstatus` | `admin` | 全局切换调试面板，显示对应玩家的状态及动画 |
| `/dc debug modelIDTag` | `admin` | 全局切换模型顶部的小标签，显示可用于 `/dc play`、`/dc menu` 的实例 ID |

两个调试开关各自保存到 `plugins/DisplayCustom/instances.json`，重启后自动恢复。旧存档默认关闭两项。调试面板对其他玩家可见。它显示基础与并行动画，独占时显示独占动画，死亡期间可显示死亡动画。

### 语言文件

默认安装简体中文 `zh_cn.properties`、繁体中文 `zh_tw.properties` 和英语 `en_us.properties`，位于 `plugins/DisplayCustom/lang/`。在 `config.yml` 中将 `language` 设置为服务端默认语言，设为 `use-player-locale: true` 时优先使用玩家的客户端语言。自定义翻译使用 UTF-8 的 `.properties`，保留消息键及 `{0}` 等参数。执行 `/dc reload` 应用更改。

### 自定义方块范例

安装插件后，启用 `plugins/DisplayCustom/resourcepacks/display-custom-block-items.zip` 对应的客户端资源包。可执行 `/dc block give block_example 1` 并手持物品右键，也可在已加载的空位置执行 `/dc block setblock ~ ~ ~3 block_example south`。朝向接受四个方位、`up`、`down`、数值偏航和 `auto`。用 `/dc list` 查看唯一实例 ID，接着用 `/dc play <实例ID> activate 1` 播放动画，或用 `/dc remove <实例ID>` 移除。

`/dc block give block_example 2[minecraft:custom_name={text:"机关"}]` 可在给予时指定原版物品组件。物品外观根据模型的 `itemModel` 写入。已放置方块会在 `instances.json` 里保存落点、朝向和实例 ID。固定碰撞方块在屏障上挖掘，无碰撞方块对准交互区域挖掘。爆炸按自定义抗性与落点距离判定，并检查原版方块遮挡。

启用碰撞的潜影贝底座可站立，受到活塞推动时显示与交互会跟随。启用 `sulfurPhysics` 的硫方怪可以被推动和反弹，潜行加普通左键可挖掘。长矛命中两种底座均不启动挖掘。[放置与测试步骤](examples/visibility-movement-test.md)

## 模型协议速查

顶层使用 `version`、`name`、`parts`，可选 `groups`、`animations`、`info`。文件用 UTF-8，文件名和 `name` 一致，匹配 `[a-z0-9_-]{1,48}`。部件和组的 ID 在模型内共用唯一命名空间。设计坐标 Y 向上、脚底 Y=0、正面 +Z，单位为方块。

| 内容 | 当前约定 |
| --- | --- |
| 部件 | `block`、`item`、`text` 对应三种展示实体。物品通过 `itemMaterial` 指定载体，`itemModel` 指向客户端资源。文字可设置颜色、透明度、背景和排版 |
| 组和骨骼 | `group` 指向父节点。可嵌套，支持独立支点。`kind:"bone"` 的 `length` 用于可视骨架和编辑器 IK |
| 姿态 | `position`、`rotation`、`scale` 均为三轴绝对局部值。旋转以度计，顺序为 `Rx × Ry × Rz`，缩放必须为正。方块由运行时补偿原生角点，物品使用资源锚点 |
| 动画 | 每段有 `duration`、`loop`、`tracks`。按秒记录，20 tick 为 1 秒。同轨时间递增。支持逐轴线性、定格、显隐、文字样式变化和声音事件 |
| 元信息和标签 | `info` 保存显示名、作者、描述、联系方式和版权。部位标签为 `body/head/arm/leg/foot`，玩家状态标签写在动画上 |
| v8 物品绑定 | 动画 `itemUse` 定义状态与匹配项。物品部件 `heldItem:"left"` 或 `"right"` 定义握点 |
| v9 并行和长矛 | 动画 `parallel` 控制叠加或独占。非循环蓄力可设 `itemUse.timing:"kinetic"` |

编辑器不限制部件、组、骨骼、动画、声音事件和关键帧数量，也不限制导入的模型 JSON 大小。大模型可能超过浏览器本地存储容量，请及时导出。服务端模型文件上限 2 MiB，组与骨骼合计最多 32 个。服务器在 `config.yml` 的 `limits` 中调整部件、普通动画、声音、每轨帧数和实例预算，`-1` 取消相应限制。全模型帧数默认是 `32 × 128 = 4096`，服务器按普通动画与每轨上限派生。默认实例预算 32，展示实体总量默认不限。

`hurt` 是 v9 受伤事件标签。动画使用 `"tags":["hurt"], "loop":false, "parallel":true`。实际受到伤害时播放一次，只覆盖有关键帧的目标。再次受伤会从头播放，跑步、蓄力等动画继续走各自的时间轴。编辑器可在「动画触发」对话框中通过「＋ 受伤动画」新建。

## 运行时与动画选择

- **玩家绑定**按睡眠、乘坐、飞行、游泳、攀爬、跳跃或下落、潜行、地面移动、站立的顺序判定。优先取匹配标签，再找同名动画。常用回退包括跑步到行走、下落到跳跃，最后尝试 `stand` 或 `idle`。身体使用连续水平朝向，最外层 `head` 节点叠加相对视角。睡眠按床尾与床向定位。
- **物品动作**只匹配模型中的 `itemUse` 规则。状态为握持 `hold`、持续使用 `charge`、一次使用 `use`。优先匹配自定义 `minecraft:item_model`、原版物品 ID、类别（如 `#bow`、`#spear`）和 `*`。举盾与拉弓属于持续使用，发射、投掷、抛竿和鞘翅助推走相应游戏事件。左手可镜像 `left_`、`right_` 骨骼。
- **并行动画**设 `parallel:true` 时只接管有轨道的节点，基础动画继续驱动其余节点。设 `false` 时独占模型，未记录节点取默认姿态。放置实例可先播放基础动画，再用 `/dc play` 叠加一层并行动画。停止会清除两层，重启只恢复基础动画。省略开关的旧物品动作沿用并行行为。
- **长矛与死亡**。长矛三段姿势按物品的 `kinetic_weapon` 有效窗口采样，松手或超时退出。绑定模型提供同名 `death` 动画时，死亡位置播放一次后清理，重生恢复绑定。
- **显示与持久化**。绑定者默认看见原版身体，自定义模型对本人隐藏。`showmemodel` 切换本人视角。其他玩家看到模型与模型握点上的真实物品，本体仍保留攻击判定。名牌跟随当前可见部件的高度，可穿透方块，潜行时隐藏。世界或区块加载后按 `instances.json` 恢复放置实例，回服或重生时恢复绑定。备份时同时保存模型文件和 `instances.json`。

## 编辑工作流

1. 导入模型 JSON。模型使用专用贴图时，载入同一模型包内的 `resourcepack.zip`。
2. 在元素树组织组和骨骼，用基础姿态模式调整默认位置。在关键帧模式制作动作。IK 在编辑器求解并写入姿态，服务端读取结果。
3. 打开「动画触发」，在对话框中选择动画并设置玩家状态标签、并行选项与物品规则。动画下拉框会列出已有的物品绑定。状态标签可跨动画重复设置，编辑器会警告并标出游戏优先使用的动画。物品握点在部件属性设置，每侧一个，通常挂到对应前臂。
4. 检查正面、侧面、背面和动作首尾。导出 JSON 或含模型及贴图依赖的资源测试包。浏览器自动保存模型，但导入的资源需要在新会话重新载入。

Paper 端负责动画、绑定与实体。客户端从资源包加载贴图和原生模型。公共颜色包 v1.1 提供完整 24 位 RGB，保留 16 个旧别名。专用角色资源应使用独立命名空间，包含对应的 `items/` 定义、`models/` 模型与贴图。

## 排错

| 现象 | 检查 |
| --- | --- |
| JSON v9 被拒，提示最高 v8 | 看启动日志或 `/dc reload` 的版本行，停服替换旧 JAR 后重启 |
| 动画数或部件数超限 | 看旧 `config.yml` 的显式值。女仆 v9 模型需要 130 部件、32 动画的额度 |
| 加载后仍显示旧姿态 | 用 `/dc modelinfo` 确认模型已加载，再重新 `spawn` 或 `use` |
| 物品规则空白 | 确认模型 JSON 中确有 `itemUse`，导入新版文件后在「动画触发」对话框选中对应动画 |
| 游戏里有肤色却没有五官 | 核对资源包优先级和面朝向。26.3 会把 ItemDisplay 的物品绕 Y 轴转 180°，本项目在源资源模型层补偿。编辑器用独立子矩阵模拟客户端旋转 |
| 浏览器脸部贴图或 UV 裁剪上下颠倒 | 检查 `ImageBitmap` 解码方向。使用新版编辑器，刷新页面并重新导入资源包 |

## 源码与详细说明

| 要改的内容 | 入口 |
| --- | --- |
| 命令、绑定、调度、调试面板 | `DisplayCustomPlugin.java` |
| 模型校验、骨骼与插值 | `Model.java`、`ModelLimits.java` |
| 状态、物品规则与长矛 | `PlayerAnimation.java`、`ItemAction.java`、`KineticCharge.java` |
| 持久化和可见性 | `PersistentModels.java`、`SelfBodyVisibility.java`、`BoundEquipment.java` |
| Blockbench 模型、动画规则、资源包 | `blockbench_plugin/bridge.mjs` 和 `scripts/model/` |
| 女仆模型与动作生成 | `scripts/adapt-deepseek-player.mjs`、`scripts/deepseek-item-actions.mjs` |

详细格式、矩阵及历史变更见 [技术文档](TECHNICAL.md)。委托其他 AI 建模时提供 [AI 建模规范](AI_MODEL_SPEC.md)，并同时提供本文的 v9 约定。另见 [Blender 桥接](blender-bridge.md)、[开发演进](DEV_HISTORY.md) 和 [YSM 女仆造型记录](../models/deepseek_ysm-v3-changes.md)。
