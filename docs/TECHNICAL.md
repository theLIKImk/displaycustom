# Display Custom 技术文档

简体中文 | [English](TECHNICAL.en.md)

当前插件 0.2.3 支持 JSON v1–v15，运行于 Paper 26.3 / Java 25。操作见 [精简开发手册](DEV_GUIDE.md)，协议示例见 [AI 建模规范](AI_MODEL_SPEC.md)，旧行为见 [开发演进](DEV_HISTORY.md)。

## 1. 组件与职责

| 组件 | 当前基线 | 职责 |
| --- | --- | --- |
| Paper 插件 | 0.2 / Java 25 / Paper 26.3 | 读取配置、管理展示实体、计算动画姿态 |
| Blockbench 扩展 | Blockbench 5.x | 模型、骨骼、关键帧的编辑和 JSON 导入导出 |
| 公共颜色包 | 1.1 / 资源格式 `[97,1]` | 16,777,216 种 RGB、旧色号与别名 |
| JSON 协议 | v1–v15 | 模型部件、动画、摆动物理、自发光、动作菜单、装备外观和动画组的交换格式 |

组件版本独立。修改 JSON 协议时需核对 Paper、Blockbench 和资源包脚本。

```mermaid
flowchart LR
    B[Blockbench 扩展] <--> J[模型 JSON v1–v15]
    J --> M[Java Model.read / validate]
    M --> I[运行时实例与动画时钟]
    I --> A[姿态工作线程]
    A --> D[主线程应用展示实体变换]
    P[颜色包生成脚本] --> R[客户端资源包]
    R --> V[Minecraft 客户端渲染]
    D --> V
```

服务端传递实体和资源引用；模型与贴图由客户端加载。服务端不会从客户端资源包读取几何。
当前资源包需手动启用，没有入服自动下载、资源包 HTTP 服务或强制接受逻辑。

主线程为工作线程准备模型、动画时钟、实例位置和上一帧摆动状态的快照。工作线程仅计算局部姿态和 v10 摆动，主线程应用结果。每个实例独立保存弹簧状态，大幅传送、跨世界、睡眠或展示实体休眠会重置状态。

## 2. 源码索引

| 路径 | 主要入口 |
| --- | --- |
| `src/main/java/io/github/displaycustom/DisplayCustomPlugin.java` | 生命周期、命令、实体创建、动画调度和清理 |
| `src/main/java/io/github/displaycustom/Model.java` | JSON 数据记录、校验、旧字段迁移、姿态采样和矩阵 |
| `src/main/java/io/github/displaycustom/SecondaryMotion.java` | 可选的骨骼惯性与阻尼回弹 |
| `src/main/java/io/github/displaycustom/ModelLimits.java` | config.yml 数量限制（部件/动画/声音/帧/实例/实体总和，-1 无上限） |
| `src/main/java/io/github/displaycustom/ModelInfo.java` | 元信息和部位/状态标签校验 |
| `src/main/java/io/github/displaycustom/PlayerAnimation.java` | 玩家状态优先级与片段回退 |
| `src/main/java/io/github/displaycustom/SpawnPlacement.java` | 身体朝向、床面与床头/床尾定位 |
| `src/main/java/io/github/displaycustom/UseRequest.java` | use 可选玩家参数与独立权限校验 |
| `src/main/java/io/github/displaycustom/PoseBlend.java` | 动画切换时变换过渡 |
| `src/main/java/io/github/displaycustom/PersistentModels.java` | instances.json 校验、读写、临时文件替换 |
| `src/main/resources/plugin.yml` | 命令注册、权限默认值及 admin 子权限 |
| `scripts/model/model-info.js` | 附加信息、部位和状态标签校验 |
| `src/main/java/io/github/displaycustom/Palette.java` | 旧 RGB 量化、公共资源键检查 |
| `scripts/model/model.js` | 模型规范化和校验 |
| `scripts/model/animation.js` | 关键帧校验、插值、帧写入 |
| `blockbench_plugin/` | Blockbench 属性编辑和模型导入导出 |
| `scripts/model/palette.js` | 颜色量化、别名、4096 色枚举 |
| `scripts/model/resource-pack.js` | 颜色包和模型颜色子集测试包生成 |
| `scripts/build-resource-pack.mjs` | 完整颜色包、示例 JSON、颜色索引和 SHA-1 |

下文提到的网页编辑器和 Blender 源码路径用于查阅历史实现。

## 3. JSON 基础格式

文件使用 UTF-8，文件名必须是 `<name>.json`。服务端只扫描 models 目录第一层、匹配 `[a-z0-9_-]{1,48}.json` 的文件。

```json
{
  "version": 1,
  "name": "technical_demo",
  "parts": [
    {
      "id": "body",
      "material": "IRON_BLOCK",
      "itemModel": "display_custom:colors/cyan",
      "position": [0, 1, 0],
      "rotation": [0, 0, 0],
      "scale": [0.8, 0.8, 0.4],
      "swing": [0, 0, 0],
      "phase": 0
    }
  ],
  "animations": {
    "idle": {
      "duration": 2,
      "loop": true,
      "tracks": {
        "body": [
          {"time": 0, "position": [0, 1, 0], "rotation": [0, 0, 0], "scale": [0.8, 0.8, 0.4]},
          {"time": 1, "position": [0, 1.1, 0], "rotation": [0, 15, 0], "scale": [0.8, 0.8, 0.4]},
          {"time": 2, "position": [0, 1, 0], "rotation": [0, 0, 0], "scale": [0.8, 0.8, 0.4]}
        ]
      }
    }
  }
}
```

### 3.1 模型和部件

| 字段 | 约束与语义 |
| --- | --- |
| `version` | 1 为旧模型；2 类型；3 组/声音；4 文字样式；5 嵌套骨骼/文字帧；6 显隐/定格；7 元信息/标签，与插件版本号独立 |
| `name` | 1–48 个小写字母、数字、下划线、短横线，与文件名一致 |
| `parts` | 本工作区扩展版为1–1024个部件，原版为1–128；数组顺序也是实例实体数组顺序 |
| `id` | 1–48 个英文字母、数字、下划线、短横线，模型内唯一 |
| `material` | 回退方块标识；服务端要求有效非空气方块 |
| `itemModel` | 可选资源键，格式 `namespace:path/subpath`；有值时覆盖物品模型，载体由 itemMaterial 决定，默认 PAPER |
| `position` | 三个有限数，范围 -32…32，方块/公共立方体表示中心，其余类型为原生锚点 |
| `rotation` | XYZ 欧拉角，单位度，范围 -360…360 |
| `scale` | 方块/公共立方体为三轴尺寸，其余为原生模型缩放倍率；范围 0.01…16；不允许负值或零 |
| `swing` | 旧版摆动幅度，三轴 -180…180，省略默认为零 |
| `phase` | 旧版摆动相位，单位度，-360…360，省略默认为零 |

部件 ID 与动画名不允许 `constructor`、`prototype`、`__proto__`。
当前三端共通的材质目录为 16 色混凝土、铁块、金块、海晶灯、玻璃；Java 还可读取其他有效方块，但两个编辑器暂不提供同等范围。
新类型使用 v2，旧 v1 仍按 itemModel 是否存在推断物品/方块。新编辑器遇到显式新字段会升级输出版本；旧服务端会拒绝 v2，避免忽略字段后错误渲染。

### 3.2 动画

- `animations` 可选，默认最多 32 个普通片段，另可定义一段 `hurt`。
- 动画名匹配 `[a-z][a-z0-9_-]{0,47}`。
- `duration` 单位秒，0.1–120；`loop` 指定是否循环。
- `tracks` 的键必须对应已有部件 ID；缺少轨道的部件保持基础姿态。
- 每轨道 1–128 帧，整个模型最多 4096 帧。
- 关键帧必须包含 `time`、`position`、`rotation`、`scale`；姿态数值范围同部件。
- 时间在 `[0,duration]` 内且严格递增，不允许重复时间戳。
- 姿态是绝对局部值，不在上一帧上叠加。
- 服务端文件上限 2 MiB（2,097,152 字节）。

### 3.3 兼容迁移

0.2 的 `color: "#RRGGBB"` 在导入时被量化为最近公共颜色，并写入 `itemModel`；规范化输出删除 `color`。
服务端只在内存转换，不改写用户原文件。未知的附加字段不能当成稳定协议扩展点，编辑器规范化时可能丢弃。

### 3.4 v2 展示类型

| 字段 | 约束与默认值 |
| --- | --- |
| `type` | block、item、text；显式类型需要 version 2 |
| `itemMaterial` | 物品类型专用的大写 Material 名，默认 PAPER，允许标识符中的数字 |
| `text` | 文字类型必需，纯字符串，最多 1024 个 UTF-16 字符、16 个显式行 |

v2 可省略 material，默认 IRON_BLOCK；所有类型保留该字段作为兼容/回退材质，服务端仍检查有效非空气方块。
itemMaterial 实际合法性由服务端 Material 注册表确认；网页只检查标识符格式并提供常用提示。
itemModel 只能用于 item；text 只能用于 text。文字未指定样式时默认白色、透明背景、阴影、居中、lineWidth 200、Billboard.FIXED；v4 起可通过 textStyle 改变颜色和排版。不解析富文本。
字段为空与不存在不应混用：空文字是有效内容，文字字段缺失则无效；空资源键无效，应删除 itemModel。

TextDisplay 与没有 itemModel 的原版 ItemDisplay 也不使用方块角点补偿。
文字预览的字体和锚点、原版物品的轮廓只是网页近似，不是 Minecraft 客户端真实资产。
Blender Bridge 0.1.1 只支持 v1 长方体，会拒绝 v2/v3 和无法表达的新类型。[开发演进](DEV_HISTORY.md)。

## 4. 几何与坐标约定

采用列向量，矩阵乘法右侧先作用：

```text
M_item  = T(position) × Rx(rotation.x) × Ry(rotation.y) × Rz(rotation.z) × S(scale)
M_block = M_item × T(-0.5, -0.5, -0.5)
```

方块原生几何从角点开始，额外平移用于把它放到部件中心；物品和文字使用各自原生锚点，不做这一补偿；公共颜色立方体的原生中心已知。
不要把 `Rx × Ry × Rz` 与不同编辑器中名为 XYZ 的欧拉模式直接等同，必须比较矩阵或变换后的角点。

运行时所有部件实体共享实例原点，部件偏移和骨骼变换写入 transformation。`/dc spawn` 复制玩家当前 XYZ，实体 yaw 取 player.getBodyYaw()，pitch 为 0；head 标签取生成时相对身体的视角。放置实例之后不追踪玩家；`/dc use` 实例每 tick 跟随目标玩家的位置、水平身体朝向与头部视角。模型没有自动落地、碰撞或寻路计算。

### 4.1 Blender 转换

```text
Minecraft(x,y,z) = Blender(x,z,-y)
C = [ 1  0  0 ]
    [ 0  0  1 ]
    [ 0 -1  0 ]
R_mc = C × R_blender × C^-1
```

1 Blender Unit 对应 1 方块，不根据 Scene Unit Scale 隐式缩放。Blender -Y 对应模型正面 +Z。
导入时使用 Blender YZX 欧拉模式并映射 `(rx,ry,rz)_mc → (rx,-rz,ry)_blender`。
导出从求值后的世界矩阵计算，使用对应 ZYX 分解获得服务端的 `Rx × Ry × Rz` 参数，并保持相邻采样的角度连续性。

可选 Empty 原点锚点在基础姿态帧取矩阵并固定：`M_relative(t) = inverse(anchor_at_base) × M_world(t)`。
随后计算实际网格包围盒中心，避免把移动过的对象原点误当成几何中心。
父级、刚性骨骼父级及约束运动会烘焙到部件轨道；JSON 不存父子关系。

## 5. 动画执行语义

相邻帧 A、B 之间：`u=(t-A.time)/(B.time-A.time)`，每个位置、角度、尺寸分量均为 `A+(B-A)×u`。
同一片段关键帧不使用四元数最短路径、球面插值或贝塞尔缓动。动画切换的运行时过渡使用四元数插值，见第 18 节。`0→360` 表示整圈，`350→10` 表示反向变化 340 度。
首帧之前保持首帧，末帧之后保持末帧。循环时先对 duration 取模，精确到结束时间即回到开头；编辑器拖动到末帧时可关闭取模以检查终点。

服务端调度每 tick 检查实例，每 tick 更新播放中模型的全部部件。
动画时间为 `(当前 tick - 开始 tick)/20 × speed`，受 TPS 影响；不是现实时间时钟。
客户端 transformation 插值时长为 1 tick，更新时重置插值延迟为 0。

`/dc play <ID> <名称> <倍速>` 从开头播放一个指定动画；倍速 0.05–20。参数缺失、逗号列表、无效动画名均拒绝。旧 playback 元数据仍可读取，但不再用作播放选择；没有隐式旧版摆动播放。
关键帧模式不叠加旧版摆动。单次动画结束保留末帧；`/dc stop` 恢复基础姿态，不是暂停。

## 6. 运行时生命周期

模型表保存 name → Model；instances 保存实例 ID → Instance；worn 保存在线绑定 UUID → 实例 ID。PersistentModels 另存放置记录和玩家期望绑定，实体对象不写入 JSON。

Instance 包含模型定义、Display 数组、原点、播放时间/倍速/动画名、owner、原隐身标志、上一玩家位置、相对头部视角、文字/显隐缓存、上一渲染矩阵和过渡起点。每个部件对应一个展示实体，groups/bone 不产生实体。

启动时释放缺失示例和资源包，加载模型及 instances.json，注册调度和事件，下一 tick 恢复已加载区块的放置实例和在线玩家绑定。模型重载时，合法新定义替换模型表；无效编辑保留旧定义；已有实例继续持有原定义，重新 spawn/use 才会采用改动。恢复记录使用当时可用模型定义。

| 事件 | 当前行为 |
| --- | --- |
| 创建失败 | 删除已创建部件 |
| 放置部件失效 | 清理活跃实例，保存记录保留 |
| 放置模型区块卸载 | 删除临时实体，保留记录，加载后恢复 |
| 世界或区块加载 | 尝试恢复相应可用记录，不强制加载区块 |
| 玩家下线/死亡/旁观 | 清理临时绑定，恢复玩家显示，保留绑定记录 |
| 玩家重连/重生 | 下一 tick 尝试恢复绑定 |
| 绑定部件失效 | 在玩家位置重建实例，保留绑定归属 |
| takeoff / remove 绑定实例 | 删除对应玩家绑定记录 |
| remove 放置实例 | 删除实体及对应放置记录；未加载记录也可删除 |
| clear | 清理活跃实体、全部放置记录与全部玩家绑定，包括离线玩家 |
| 停服/插件停用 | 移除临时实体，保留磁盘记录供下次恢复 |

实体设置 persistent=false、invulnerable=true、采用环境亮度、viewRange=1、teleportDuration=1。持久化依赖插件记录，不依赖原生实体存档。0.2.3 已取消活跃实例数量额度。游戏内承载量尚无压测记录。

## 7. 公共颜色资源包

完整资源包包含 4115 个文件：元数据、4112 个物品定义、一个共享几何、一张白色 PNG。
其中 4096 个颜色由 RGB 各 16 级组合，另外 16 个为命名别名。

```text
assets/display_custom/items/colors/rrggbb.json
assets/display_custom/items/colors/red.json
assets/display_custom/models/colors/unit_cube.json
assets/display_custom/textures/item/colors/white.png
```

颜色键 `display_custom:colors/rrggbb` 要求每个通道是 `00,11,...,ff`。
旧 RGB 量化公式为 `round(channel/17)×17`。公共前缀内不存在的颜色会在配置校验阶段拒绝。
其他命名空间资源只校验键格式，实际是否存在由客户端资源包决定。

```json
{
  "model": {
    "type": "minecraft:model",
    "model": "display_custom:colors/unit_cube",
    "tints": [{"type": "minecraft:constant", "value": 16711680}]
  }
}
```

几何各面使用 `tintindex:0`，纹理位于 item 图集目录。颜色不来自实例 `color` 参数，也不依赖原版纸模型覆盖。
完整包只写 `assets/display_custom/`。其他资源包若使用相同路径仍会按优先级覆盖；命名空间隔离不是对所有第三方包的绝对冲突保证。

编辑器的颜色子集测试包是外层 ZIP，包含内层 `resourcepack.zip`、模型 JSON、说明。
导出子集会把方块部件转换为公共颜色立方体，不能保持原版方块纹理，也不能打包任意第三方几何。
已有完整颜色包时直接导出模型 JSON 即可。SHA-1 文件用于分发核对，没有承担签名或认证功能。

## 8. Blender 烘焙与误差检查

1. 在基础姿态帧读取几何，确认每对象是 8 顶点、6 四边形、6 个有效表面的局部轴对齐长方体。
2. 读取 evaluated depsgraph，包含实际启用的 Action、NLA 和约束求值。
3. 分解相对矩阵，拒绝剪切、零/负缩放、蒙皮修改器、Shape Keys、变化的网格几何。
4. 按 `(结束帧-开始帧)/(FPS/FPS Base)` 计算秒数。
5. 以配置烘焙频率建立初始采样，检查各区间中点的八角点偏差；超出容差则细分，最多 128 个采样点/片段。
6. 保留欧拉角连续性、移除数值共线采样，简化后再次检查。失败时回退到原轨道或拒绝导出。
7. 校验最终协议限制，以临时文件加 replace 写入 JSON 和一致性报告；导出后恢复原场景帧。

默认容差 0.005 方块，允许设置 0.0001–0.1。报告写到 `<name>.consistency.json`，文件名不符合模型扫描规则，服务端不会误加载它。
检查是离散采样及中点检查，不是连续误差的数学证明；高频驱动器、网络插值和不同渲染器光照都不在几何一致性保证范围内。
JSON 导入总是创建新集合，不删除用户已有场景；多个动画安排到不同时间线区间。

## 9. 网页编辑器状态与数值交互

模型是编辑器主要数据源；多选 ID、主选元素、基础/关键帧编辑模式、动画名、时间游标、播放标记为界面状态。
修改通过校验后进入撤销历史，历史最多 80 个模型快照；JSON 导出保存全部动画，不只当前片段。
只有明确进入“关键帧编辑”才会在游标处自动记录 TRS；默认基础姿态模式直接修改部件默认值，即使已经选择了动画。
更改时长仅调整尾部空白，保留帧与声音时间，缩短不得越过已有内容；删除、重命名、复制部件会同步处理轨道。

数字框左侧轴标可左右拖动，增量为 `水平像素 × step / 6 × 修饰键系数`，Shift 为 0.1、Ctrl 为 10，Shift 优先。
拖动开始保存完整模型快照，移动中仅预览并校验，结束后只入一次历史；Escape 或 pointercancel 恢复原快照。
聚焦数字框后滚轮每事件改变一个 step，未聚焦时不拦截滚动。值按字段范围夹紧，保留至 6 位小数。
部件列表按稳定 ID 更新 DOM 节点，避免数字框失焦提交时替换目标按钮而吞掉选择点击。
类型切换重建对应预览并释放旧贴图/几何，文字用 CanvasTexture、原版物品用轮廓示意、第三方模型用线框立方体。

自动保存使用当前 origin 的 localStorage 键 `display-custom-workspace-v1`，首次迁移旧 `display-custom-model-v1`；最多 20 个模型标签，分别维护撤销历史。模型修改未导出时关闭文档需确认，离开页面请求原生 beforeunload 提示。声音资源与撤销历史不持久化。
静态服务器仅监听 `127.0.2`，默认端口 4173，支持 PORT 环境变量；没有模型上传接口。
网页主要模拟几何和基本颜色，不模拟完整 Minecraft 着色器或加载任意资源模型。

## 10. 构建与验证

```powershell
./build.ps1
```

构建顺序：npm ci → 颜色包/示例生成 → JavaScript 测试 → 编辑器 build → 声音测试包/示例生成 → Maven clean package → Blender ZIP → 完整测试包。
普通构建不启动 Blender，也不会重新生成 `.blend` 示例。已有示例存在时打包脚本会将其包含在完整包中。

Blender 独立验证：

```powershell
& 'C:\Program Files\Blender Foundation\Blender 4.5\blender.exe' --background --factory-startup --python-exit-code 1 --python scripts/test-blender-bridge.py
```

该脚本只在新的后台 factory-startup 进程创建测试场景，并写出 Blender 原生求值角点样本到 `src/test/resources/blender/`。
`editor/test/blender.test.js` 和 `BlenderConsistencyTest.java` 读取同一模型及角点样本，比较各采样时刻，门槛为 `1e-5` 方块。
基础几何、动画、颜色库、迁移和边界测试分别位于各端 test 目录。最近的构建记录为 51 项 Java 测试、62 项编辑器测试通过。Blender 一致性验证仍沿用既有 v1 角点样本。

角点样本验证的是长方体几何及其动画；不能代替原版物品真实几何、文字字形和客户端排版验证。已验证结果不等同于全部游戏客户端场景验证。新的渲染类型、协议字段或插值模式必须补充跨端样本，不能只检查 JSON 能否解析。

## 11. 扩展约束与待办

| 扩展 | 状态与改动范围 |
| --- | --- |
| 原版物品配置 | 0.4.0 已接入 itemMaterial 和 ItemDisplay；网页轮廓近似，客户端显示真实模型 |
| TextDisplay | v4 支持文字静态样式；v5 支持文字内容关键帧、颜色和不透明度渐变；自定义字体与朝向模式尚未开放 |
| 实例持久化 | 0.11.0 实现独立记录与加载恢复，详见第 19 节 |
| 玩家外观替换 | 0.10 起支持绑定、状态与视角同步；第一人称手持物/装备显示仍受客户端影响 |
| AI、碰撞、伤害 | 尚未实现；展示与行为实体应分别管理 |
| 骨骼/支点协议 | v5 支持嵌套组和带独立支点的骨骼；网页编辑器可烘焙 CCD IK；Blender 当前只能烘焙成平面部件轨道 |
| 任意网格资源导出 | 尚未实现；不能把 Blender 网格直接当原版物品模型 |

新增字段应有明确默认值和旧数据迁移规则。type 已在 v2 引入；旧数据继续按 itemModel 是否存在推断实体类型。
Blender 遇到不能表达的新部件应明确拒绝或完整保留，不能丢弃字段后当作普通立方体导出。


## 12. JSON v3：元素组、播放列表与声音

v3 操作与限制见 [开发演进](DEV_HISTORY.md)。v1/v2 服务端会拒绝 v3，防止忽略组或声音后静默产生错误结果。Java 服务端在低版本文件出现这些扩展字段时也会拒绝；网页导入时规范化升级版本。

- `groups`：数量无固定上限，每组包含 `{id,position,rotation,scale}`。ID 与部件共用唯一空间。部件可用 `group` 引用一个组。组无实体；v3 原始定义无嵌套，v5 可嵌套并设置支点，坐标范围与 TRS 轨道相同。
- `animations.<name>.tracks` 的键也可引用组 ID；完整 TRS 轨道仍逐轴线性插值。
- `playback.animations`：旧 v3 元数据，有序、不重复的最多 16 个有效片段名；0.7 播放命令忽略此列表。旧的多轨道求值辅助方法仍可接受列表：同一目标存在多条轨道时，最后一个有该目标轨道的片段覆盖其完整局部 TRS；未跟踪目标使用基础姿态。
- `animations.<name>.sounds`：最多 128 个 `{time,sound,volume,pitch}`；`sound` 是命名空间事件名，volume 默认 1、范围 0…4，pitch 默认 1、范围 0.5…2，time 在片段范围内。

取样后合成 `Mgroup × Mpart × Cblock`。网页直接给 Mesh 设置完整 Matrix4，避免非等比父级缩放与旋转组合产生的剪切在 TRS 分解时丢失；Java 使用 JOML 矩阵相乘。`Cblock` 仅用于方块原生角点补偿。

服务端每 tick 检查 `(previous,current]` 内的声音事件，播放初始 previous 为 -0.000001，保证 t=0 恰好触发。循环事件按周期扩展到绝对时间；单次事件不会在后续 tick 重播。可视矩阵每 tick 更新，结束时强制取样最终矩阵。声音位置为模型生成原点，调用字符串资源名重载的 World.playSound，RECORDS 分类。已经发出的单次声音不被 stop 截断。

新增模块：`editor/src/timeline.js` 管理逐目标轨道与声音标记；`groups.js` 合成父级矩阵；`documents.js` 管理工作区序列化与导出状态；`sound-bank.js` 解析本地 ZIP 内的 sounds.json 与 OGG。试听 ZIP 文件最多 32 MB、解压匹配音频总计最多 128 MB，单文件最多 16 MB；不会将 ZIP 内容作为脚本执行。

声音测试包提供 `display_custom_test:chime`。它由 `scripts/build-sound-test.mjs` 打包已有的 OGG，无需构建时安装 FFmpeg。公共颜色资源包版本为 0.3.0。


## 13. 编辑器 0.5.1 交互修复

详见 [开发演进](DEV_HISTORY.md)。服务端与 JSON 协议无改动。

`editing.js` 统一基础姿态/帧修改、片段时长、公共立方体颜色、多选以及世界方向移动。`hierarchy-drag.js` 使用 Pointer Events、pointer capture 和命中行 ID 完成单次拖放，Esc/pointercancel 回滚。`TransformControls` 移动一个代理锚点，基于拖动前完整模型快照计算选中目标坐标；组与子元素同时选中时仅处理根选中目标，组内元素的世界偏移通过父矩阵逆线性变换转回局部坐标。一次有效拖动只记一条历史。

时间轴宽度是 duration × pixelsPerSecond，帧和声音仍按 time/duration 放置，因而同一刻度下时长变化不改变既有帧的像素位置。时间轴内容可横向滚动；不再按时长比重写时间。颜色控件对 block/item 均可见，选择公共颜色时使用现有 itemModel 协议，保持原方块材质作为恢复值。


## 14. JSON v4：文字样式

[开发演进](DEV_HISTORY.md)。`Part.textStyle` 仅用于 text 实体，出现时要求 version 4。服务端兼容 v1–v3 的原有默认文字外观，旧服务端拒绝 v4。Blender Bridge 仍只接受 v1，不改变已有烘焙语义。

`editor/src/text-style.js` 统一默认值、校验、百分比与字节映射、纯文本换行。`part-preview.js` 为背景和文字分别设置 Canvas globalAlpha，渲染 shadow/bold/italic/alignment，seeThrough 对应关闭文字材质 depthTest；贴图分配上限为 4096×8192。编辑器的透明度滑块使用独立模型快照，结束拖动才提交一条历史。

`TextStyle.java` 使用有默认值的记录表示 RGB、Alpha、样式和排版属性；严格检查 JSON 类型，避免 Gson 将小数截断为整数或把字符串转换成布尔值。`TextDisplays.configure` 将样式映射到 Adventure Component 和 Paper TextDisplay；背景关闭 defaultBackground 后写入独立 ARGB，文字 Alpha 通过 signed byte 传递。v4 样式仅用于部件默认值；v5 允许轨道帧附带文字内容与样式，详见下节。

`TextStyleTest` 用接口动态代理捕获 Paper 设置调用，检查 RGB、byte、ARGB 和排版标志；实际浏览器下载文件额外经过 Java Model.read 验证。原生客户端最终渲染仍需连服确认。


### 0.7 数据与计算补充

以 [开发演进](DEV_HISTORY.md) 为准。组矩阵递归为 `parent × T(position) × T(pivot) × Rxyz × S × T(-pivot)`；部件继续沿用各展示类型的原生锚点补偿。组不生成实体。父级必须存在、无循环，深度不超过 32。

文字轨道的 TRS 逐轴线性插值；可选 text 在事件时间跳变，textStyle 的 RGB 通道和两个 alpha 字节分别线性插值并四舍五入，其余字段跳变。首个文字样式事件晚于 0 秒时，0 秒使用部件默认样式。只有文字目标允许文字载荷。Java Model.sampleText 与 JS sampleText 保持同一语义。

IK 仅在编辑器运行，CCD 每次最多 48 轮、末端误差目标 0.001。旋转差转回父级局部四元数，再保存为 XYZ 欧拉角关键帧或基础姿态；服务端不求解 IK，只计算已保存 TRS。链及祖先要求等比缩放，目标为模型坐标。

文字样式每 tick 取样，只有外观发生变化时才更新 TextDisplay；倍速同时作用于 TRS、文字与声音事件时钟。当前生成朝向按第 4 节，使用水平 bodyYaw 和独立 head 标签视角；不施加前移。

资源预览由 resource-preview.js 解析 ZIP，浏览器内解码 PNG；导出时跟随物品定义、模型父级及贴图引用收集资产。只写所需资源路径，不替换无关原版资源。资源银行只驻留当前网页内存，模型 JSON 保存引用；跨刷新需重导入 ZIP，分享时使用资源测试包。


## 15. 0.8 显隐和离散动画（v6）

操作见 [开发演进](DEV_HISTORY.md)。Animation.interpolation 可选 linear/step，默认 linear；Keyframe.interpolation 可选并覆盖该帧到下一帧的过渡模式。step 在半开区间 [A.time,B.time) 保持 A 的 TRS，在 B.time 精确切换为 B。文字样式的 RGB/alpha 同步遵守当前段的定格设置，文本仍按事件跳变。

Keyframe.visible 可选布尔值，按目标轨道保持最近显式事件；第一个事件之前默认 true。有效可见性为自身与全部祖先状态的逻辑与，不由子节点覆盖父组隐藏。stop 恢复默认全显示。循环在末端回到 0；非循环动画保留末端姿态及显隐。

网页使用 Mesh.visible，不改写模型缩放。服务端保留实体，隐藏时把计算后的渲染矩阵乘以零缩放；显隐切换或任一自身/祖先的定格区间标记改变时，将客户端 transformation interpolationDuration 设置为 0，其他更新为 1 tick；同一父组定格区间内不阻断子部件的连续运动。动画速度仍共用原时钟。零缩放仅是运行时隐藏实现，JSON 的合法尺寸限制不变，显示后恢复原矩阵。

v1–v5 继续读取；包含新字段的旧版本服务端明确拒绝。网页导入时规范升级为 v6，复制、移动帧与 TRS 修改保留新属性。验证覆盖时间边界、稀疏显隐事件、祖先隐藏、循环、线性覆盖、文字定格和无效类型。


## 16. 0.9 组合工具与骨骼交互

combined-gizmo.js 管理三个独立 TransformControls 及代理对象，单个指针只分配给一个工具；按规模区分内侧缩放、中间平移、外侧旋转。工具分别开启，不互斥。重叠命中优先缩放/平移，再旋转；Alt 让出工具命中，供骨骼直接拖动。Three.js 固定版本的 picker 接入集中在这个模块。

rotateSelection 使用世界旋转差转回父坐标系，在单节点支点或多根节点共同中心应用旋转；nearestEuler 选择最靠近上一预览角度的等价 XYZ 欧拉角，保留跨 180° 与 360° 的连续表示。祖先非等比或剪切时拒绝世界旋转，以避免无法用局部 TRS 精确表示。

骨骼辅助几何不进入模型协议，分别由锥形杆与末端球构成，显示在部件上方并参与拾取。移动节点通过父矩阵逆线性变换回局部坐标；IK 拖动末端将相机平面拖动目标交给现有 CCD 烘焙。每次拖动从原模型快照求值，一次提交历史；取消恢复快照。辅助骨架在隐藏节点时随之隐藏，可独立关闭。

hierarchyNodes 生成可见树行；折叠 ID 存入每个 document 的 collapsed 数组及工作区，不写入模型 JSON，不影响服务端或动画轨道。选中隐藏分支时仅展开其祖先。


## 0.10 运行时更新

详见 [开发演进](DEV_HISTORY.md)。Model 增加 info，Part/Group/Animation 增加 tags，保留旧构造函数。PlayerAnimation 提供独立于 Bukkit 的状态选择和回退。spawn 使用 bodyYaw 和零 pitch，head 节点在支点附加视角旋转。Instance 保存 owner、原隐身状态、上一位置和视角；每 tick 跟随玩家、切换标签动画。卸载/死亡/下线/停用清理模型并撤销本插件隐藏请求。0.11 起绑定持久化，展示实体丢失时在玩家位置重新生成。


## 17. JSON v7 与玩家状态

顶层 info 支持 name（显示名，128 字符）、author（128）、description（2048）、contact（256）、copyright（1024）。均为可选字符串；不允许未知 info 字段、§ 格式码或除换行/制表符外的控制字符。顶层 name 仍是命令和文件 ID。附加信息是模型作者声明，不构成身份或版权认证。

parts/groups 的 tags 每节点最多一个，允许 body/head/arm/leg/foot；动画 tags 可有多个状态，跨动画的重复状态标签允许保存，自动播放取模型文件中第一个匹配项。新增字段要求 v7；网页编辑器填写后自动升级文件版本，服务端校验低版本携带新字段时拒绝。Java 记录类保留旧构造函数，便于旧测试/调用点编译。

head 在最外层标记节点的 position+pivot 支点附加 `Ry(-relativeYaw) × Rx(pitch)`；后代 head 标签不重复添加视角。推荐颈部节点中立、等比缩放，将整套头发/附件挂到它下面。其他部位标签用于描述结构，不会取消其祖先变换。相对 yaw 归一到 [-180,180)，身体连续水平旋转，不量化为 90°。

PlayerAnimation 的判断顺序：sleep → sit → fly → swim → climb → jump/fall → sneak/sneak_walk → run/walk → stand。移动由每 tick 的水平位置差判断，平方距离大于 0.000025 且小于 16；排除传送级位移。疾跑还需 isSprinting，离地上升速度阈值 0.02。攀爬由 isClimbing 判定，接触梯子静止时也可能成立。坐姿依据 isInsideVehicle，不直接对接第三方视觉坐姿。

| 状态标签 | 回退顺序（各候选先标签、再同名动画） |
| --- | --- |
| stand | stand → idle 同名 → 基础姿态 |
| run | run → walk → stand/idle → 基础姿态 |
| sneak_walk | sneak_walk → sneak → walk → stand/idle → 基础姿态 |
| fall | fall → jump → stand/idle → 基础姿态 |
| 其他 | 对应标签/同名 → stand/idle → 基础姿态 |

只有选择的动画名称改变才重置时间。单次片段结束保持末帧至状态切换；没有标签的旧模型也可用同名片段兼容。绑定用 jump 动画不要重复添加整体腾空，实际玩家 XYZ 已包含跳高。

睡眠使用玩家正在睡的床的位置与 Bed 朝向，按 HEAD/FOOT 规范为床尾中心，原点 Y=床块 Y+0.5625，pitch=0。床朝 NORTH/EAST/SOUTH/WEST 时实体 yaw 分别为 0/90/180/-90，让模型局部 -Z 指向床头。动画负责将身体沿局部 -Z 躺平并调节厚度高度；睡眠时 headYaw/headPitch 归零。DeepSeek 适配模型使用根旋转 X=-90° 和局部 Y=0.16。其他比例模型需自行匹配床面，床定位不保证所有外形自动贴合。

## 18. 0.11 动画切换过渡

follow 和手动 play 调用时捕获上次显示矩阵；未来 4 tick 按权重 `(tick-blendStart+1)/4` 向新动画的当前采样姿态过渡，首 tick 权重 0.25。连续切换从当前显示矩阵重新捕获，避免回到基础姿态。

PoseBlend 分解部件最终变换矩阵：平移、缩放线性插值，归一化四元数做 slerp。JSON 帧内部仍按欧拉数值逐轴插值，整圈动画语义不变。显隐或定格区间变化使用即时变换，进出 sleep 因床锚点变化不做过渡。零缩放端点直接采用目标矩阵。不同姿势的骨骼连接、非均匀缩放产生的剪切在最终矩阵分解时不保证精确保持，需客户端检查观感。

## 19. 0.11 持久化格式与恢复

文件 `plugins/DisplayCustom/instances.json` 与模型 JSON 分离，自有 `version: 1`，不是模型 v7。

```json
{
  "version": 1,
  "placed": {
    "a1b2c3d4": {
      "id": "a1b2c3d4", "model": "demo",
      "world": "00000000-0000-0000-0000-000000000001",
      "x": 12.25, "y": 64, "z": -8.75,
      "yaw": 90, "pitch": 0, "headYaw": 15, "headPitch": -10,
      "animation": "idle", "speed": 1, "playing": true
    }
  },
  "players": {"00000000-0000-0000-0000-000000000002": "demo"}
}
```

世界和玩家用 UUID，而不是可修改名称；placed 键和 id 都是 8 位小写十六进制。世界/模型暂缺时保留期望状态，恢复需要世界、模型和区块同时可用。恢复放置实例保留 ID；临时创建使用新 ID，注册后替换为原 ID，避免与记录冲突。玩家绑定重建会生成新实例 ID。

spawn/use/takeoff/remove/clear/play/stop 改变持久状态时写盘。临时实体清理不删除记录；停服前无需重新序列化实体。模型名是引用，文件不复制模型定义、纹理、动画精确进度或过渡缓存。恢复 playing=true 的记录从所选动画开头播放；playing=false 恢复基础姿态。单次动画自然结束不会自动更新保存的 playing，因此下次恢复可能重播。

保存先写同目录临时文件，再尝试 ATOMIC_MOVE+REPLACE_EXISTING；文件系统不支持原子移动时降级为替换。失败记录日志并向命令发送者报错，内存操作可能已生效。启动读取损坏/不支持版本时停用插件，不覆盖原文件。备份需要包含模型目录、instances.json 和自定义资源文件；不在插件运行时手工改状态文件。

remove 可删除未加载放置记录；clear 会清空离线玩家绑定。旧版本未曾落盘的实例无法恢复。当前无持久化记录数量上限或完整文件大小限制，管理端应控制记录规模。

## 20. 当前命令与权限

| 命令 | 所需权限（admin 可覆盖全部） |
| --- | --- |
| `/dc`、`/dc help`、`/dc pack`、`/dc list` | displaycustom.info |
| `/dc modelinfo <模型名称>` | displaycustom.info |
| `/dc use <模型名称>`、`/dc takeoff` | displaycustom.use |
| `/dc showmemodel` | displaycustom.use |
| `/dc debug playerstatus` | displaycustom.admin |
| `/dc use <模型名称> <玩家>` | displaycustom.use 和 displaycustom.use.others |
| `/dc spawn [模型名]` | displaycustom.spawn |
| `/dc remove <ID>` | displaycustom.remove |
| `/dc play <ID> <动画名> <倍速>` | displaycustom.play |
| `/dc stop <ID>` | displaycustom.stop |
| `/dc clear` | displaycustom.clear |
| `/dc reload` | displaycustom.reload |

displaycustom.admin 默认 OP，拥有全部子权限。plugin.yml 不在 dc 根命令上设置 admin 门禁，由 onCommand 逐项校验。info 默认 true，其余默认 OP；admin 声明全部子权限。命令补全先按基础权限过滤，再为有 use.others 权限者补全可见在线玩家名。play/stop 不允许修改绑定实例，绑定由玩家状态驱动。

use 的第三参数即使指定自己也需要 use.others。目标必须是在线玩家完整名称（当前校验 `[a-zA-Z0-9_]{1,16}`），不接受选择器、UUID 或离线目标。控制台必须指定玩家。被设置的玩家不需持有 use 权限，记录写入目标 UUID；目标自行 takeoff 仍需 use 权限。仅有 use.others 而没有 use 不能执行命令。

remove/play/stop 的权限作用于任意对应实例，不具备“仅管理自己生成模型”的所有权限制。info/list 会暴露模型信息和实例 ID，服务器可显式关闭 info。死亡、旁观、模型不存在、容量不足等原有条件仍适用于指定目标。

## 21. 交付与验证边界

当前产物为 `target/display-custom-0.2.jar`、`editor/dist/` 和 `release/display-custom-test-0.2.zip`。仅修改文档时重新组装发行 ZIP，无需重新编译 JAR。

51 项 Java 测试覆盖基础几何、骨骼、文字、状态优先级、床四向定位、过渡矩阵端点、持久文件往返/损坏拒绝、use 可选玩家参数权限及控制台参数。测试不是完整 Bukkit 服务器模拟；联机可见性、网络插值观感、其他插件交互以及真实停服重启恢复尚需游戏内验证。

## 22. 工作区扩展增量（0.11.1）

本工作区在 0.11.1 基线上的增量改动，详细行为与实现记录见 [开发演进](DEV_HISTORY.md)：

- **ModelLimits（config.yml）**：部件/动画/声音/关键帧四项校验改为可配置，新增全服实例数（`max-instances`，默认 32）与全服展示实体总和（`max-total-entities`，默认 -1 无上限）；`/dc spawn` 与 `/dc use` 生成前检查预算。
- **绑定可见性**：本体用原版隐身标志（保留 hitbox，可被攻击；曾用 hideEntity 导致无法攻击，已回退）；模型部件与名牌对佩戴者默认隐藏，`/dc showmemodel` 切换。
- **头顶名牌**：绑定实例专属 TextDisplay 按最终显示矩阵估算高度。隐藏节点不参与，方块和物品按各自锚点估算体积，文字取锚点。名牌可穿透方块，潜行时隐藏。
- **调试面板**：`/dc debug playerstatus` 全局开关（admin 权限）；每在线玩家一个自身状态面板（身体左侧 2.2 方块、脚部 +0.6 高度、左对齐、互相可见本人不可见），手持物品用独立 ItemDisplay 列展示（上主手下副手带文字标签）。位置每 10 tick 刷新，动画文字每 tick 按变化更新。
- 测试总数从 42 增至 44 项（新增配置限制与无上限行为用例）；pom resources 白名单加入 config.yml。

## 23. 绑定模型的物品动作与死亡动画

扩展版默认支持 32 个命名动画。已有服务器若在 config.yml 显式设置了较小的 `limits.max-animations`，须调整到能容纳模型全部动画的值。网页编辑器接受 32 个动画。旧模型仍可使用 v1–v7。

插件将游戏输入转换为握持、蓄力或使用状态，再根据模型的 `itemUse` 规则选择动画。下表是 `deepseek_maid_player` 模型的配置示例，动画可在编辑器中重命名。

| 动画名称 | 触发 |
| --- | --- |
| `use_sword`、`use_spear`、`use_axe`、`use_mace`、`use_pickaxe`、`use_other` | 对应物品挥手或工具交互 |
| `use_shield`、`use_bow`、`use_crossbow`、`use_trident` | 举盾或蓄力 |
| `release_bow`、`release_crossbow`、`release_trident` | 射击、投掷或激流 |
| `use_fishing_rod`、`use_elytra` | 抛竿、鞘翅烟花助推。普通滑翔沿用 `fly` |
| `death` | 死亡位置播放一次，播完清理临时实例，重生恢复原绑定 |

物品动作使用独立时钟，只覆盖动作中有轨道的节点。动作控制的节点及其后代跳过站立、行走等基础状态切换的矩阵混合。为双手兼容，按右手姿势制作，对称骨骼用 `left_` 和 `right_` 命名，实际左手触发时镜像。基础状态继续使用现有标签。

### JSON v8 物品规则与手持占位符

动画可设置 `"itemUse": {"state": "charge", "items": ["example:longbow", "minecraft:bow", "#bow"]}`。状态包括 `hold`（握持）、`charge`（持续使用时的蓄力或举盾）、`use`（使用事件，一次播放）。同一状态中一个选择键只能分配给一个动画。匹配按自定义 `minecraft:item_model` 组件、原版物品 ID、类别选择键、通配符 `*` 的顺序进行。没有匹配的规则时保持当前基础状态。旧版模型可在编辑器中添加显式规则。类别选择键示例为 `#spear`、`#pickaxe`。

运行时优先应用实际持续使用的蓄力，其次为正在播放的使用动作，再其次为握持。握持规则同时匹配两手时优先主手。蓄力未松开时保持末帧，若动画开启循环则持续播放。射击与投掷事件有短暂优先权，避免该 tick 尚未清除的蓄力状态抢回动作。

物品部件可以设置 `"heldItem":"left"` 或 `"heldItem":"right"`，每侧最多一个，不能同时设置静态 `itemModel`。部件的父级、局部 TRS 和动画轨道决定握点，通常挂在对应前臂骨骼。ItemDisplay 使用对应侧的原版第三人称手持模式，按玩家主手方向映射物品栏，并保留实际物品组件。26.3 客户端的盾牌和三叉戟在手持与使用状态间复用相同的原版几何。插件在玩家使用对应物品时应用原版使用姿态的变换。空手和放置实例的占位符不显示实物。胸槽鞘翅由原版玩家装备层显示。

## 24. JSON v9 并行动画与长矛计时

- 每段动画可设置 `"parallel": true`。有基础动画时，并行动画接管自己有关键帧的节点，其余节点继续基础动画。设为 `false` 时，动画独占模型，未记录的节点采用默认姿态。旧文件省略该字段时，物品动作沿用并行，其他动画沿用独占。
- 绑定模型由状态和物品规则选择动作。放置模型可用 `/dc play` 先播放基础动画，再播放一段勾选并行的动画。放置模型只保留一层并行动画，重启只恢复基础动画。`/dc stop` 清除两层。编辑器可选一个基础动画与当前并行动画一起预览。
- 非循环蓄力动画可设置 `"itemUse": {"state":"charge","items":["#spear"],"timing":"kinetic"}`。时间轴按三等份制作姿势，插件使用物品的 `kinetic_weapon` 组件，把脱骑、击退和伤害有效期分别映射到三个区段。超过伤害有效期便结束蓄力动画，松键也会退出。编辑器预览使用作者时间轴，具体阶段时长由游戏物品决定。

## 25. JSON v15 隐藏标签与可移动方块

### 节点显隐

`hidden` 可设置在部件、组或骨骼上，能与一个部位标签共存。姿态采样把自身与各级祖先的显隐合并，任一节点带 `hidden`，该部件在服务端和网页预览中均保持隐藏。关键帧、动作菜单和装备显隐规则无法覆盖这个标签。动态显隐应使用 `visible` 关键帧，从第 0 帧写入初始状态。组的显隐关键帧会传给全部子孙部件。

### 底座与攻击

| 方块配置 | 碰撞与交互 |
| --- | --- |
| 省略 `block.movementBase` | 固定方块。启用碰撞时使用屏障，否则使用交互实体 |
| `movementBase: "shulker"` 且启用碰撞 | 使用原版潜影贝的碰撞箱和交互。服务器向客户端发送实体数据，隐身标志只隐藏外观，客户端仍可计算站立与走动 |
| `movementBase: "shulker"` 且关闭碰撞 | 使用交互实体，保留命令和 API 移动功能 |
| `movementBase: "sulfur_cube"` | 隐形硫方怪搭配交互实体。设置 `sulfurPhysics: true` 可受击移动并反弹 |

长矛命中两种移动底座均不进入挖掘流程。开启物理的硫方怪会接受攻击推动，潜行加普通左键用于挖掘。移动底座及交互实体由插件按区块创建和清理。旧潜影贝实例加载时会清理先前版本留在落点的屏障，并在放置记录中标记已迁移。模型碰撞和物理配置在放置时保存，要更改已有实例的配置需重新放置。

### 活塞跟随与存档

`CustomBlocks.followMovementBases()` 在主线程每 tick 读取原生潜影贝和启用物理的硫方怪的位置。活塞推动潜影贝时，插件采用实体实际落点。目标合法后更新落点索引、交互位置和展示实体原点，并保留 ID、模型朝向与播放时钟。移动检查世界边界、高度、区块加载和目标格占用情况。区块卸载处理前也会同步一次，以免按旧落点清理已移走的实例。

通过 `/dc block move` 或 `DisplayCustomService.moveBlock` 移动时，目标是同一世界的已加载空方格，落点和朝向随命令立即保存。活塞和物理移动先更新内存记录，最多每 40 tick 批量写入一次 `instances.json`，停服时也会写入。恢复时使用最近成功保存的落点。[模型字段](AI_MODEL_SPEC.md#18-json-v15-隐藏标签与移动方块) · [测试步骤](examples/visibility-movement-test.md)

## 26. 0.2.2 骨骼视角、摆动与调试存档

配置了 `look` 的节点使用祖先的无视角矩阵。该矩阵保留采样后的局部动画与物理摆动，因此即使独立节点嵌在头骨下，头骨动画仍生效，头骨的实时视角旋转与抬升则由独立节点自己的设置替代。批量采样只在模型存在带父级的独立节点且视角角度非零时构建该矩阵缓存。

模型内的布料和发束碰撞在同一个姿态任务中求解。弹簧从骨骼支点的位置和施加摆动前的世界朝向采样惯性，转角增量跨越 360° 时按最短角度计算。设置了 `fallResponse` 的骨骼用支点的下降速度驱动上扬。未播放动画的放置实例在物理底座移动时也会更新姿态。每帧只对启用 `physics.contact` 的骨骼检查碰撞，并缓存本帧碰撞盒的逆矩阵。求解器在碰撞盒局部空间扫过从上一姿态到目标姿态的探测点路径，接触时截停弹簧并清除角速度。关键帧将盒体挪到探测点上时，会尝试在有限摆角内恢复。[字段与测试范例](AI_MODEL_SPEC.md#json-v15-布料与发束的骨骼碰撞)

`instances.json` 的可选 `debug` 对象保存 `playerStatus` 和 `modelIdTag`。旧存档缺少此对象时，两项默认关闭。

## 27. 0.2.3 模型额度与发束下垂

服务端不设模型文件大小、部件、组、骨骼、动画、声音事件、关键帧、活跃实例或展示实体数量上限。旧配置中的 `limits.*` 已停用，无需迁移。每 tick 的更新预算用于调度，超过预算的实例会排到后续 tick。编辑器不设模型 JSON 大小上限，浏览器本地存储容量仍由浏览器决定。

姿态采样在关键帧和视角旋转后应用 `gravity` 与 `frontDrape`，再计算惯性与碰撞。[字段说明](AI_MODEL_SPEC.md#13-json-v10-骨骼摆动物理)
