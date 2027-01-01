# Display Custom 模型 JSON 生成规范（供 AI 使用）

简体中文 | [English](AI_MODEL_SPEC.en.md)

适用 Display Custom 0.11.2 / Display Studio 0.11.1、Paper 26.3 和 Java 25。
协议基线为 JSON `version: 7`。物品触发和手持占位符使用 v8，并行动画使用 v9，骨骼摆动物理使用 v10，部件自发光使用 v11，动作菜单使用 v12，自定义方块使用 v13，装备外观和动画组使用 v14，隐藏标签和移动底座使用 v15。

本文可单独交给其他 AI。生成目标是本插件的展示实体组合模型，不是 Minecraft 原生资源模型 JSON、Blockbench `.bbmodel`、glTF 或 Blender 场景。

## 1. 给生成模型的 AI 的指令

> 你需要依据本文生成 Display Custom 模型文件。
>
> - 输出严格合法的 UTF-8 JSON，常规模型用 `"version": 7`，按所用字段升级版本。
> - 最终文件只包含 JSON，不加入 Markdown 围栏、注释、说明文字或省略号。
> - 所有几何由 block/item/text 部件组成。骨骼和组写在顶层 groups，不能写成部件类型。
> - 显式填写每个部件、组和关键帧的 position、rotation、scale 三个数组。
> - 用局部坐标组织可活动部件。身体、头、上臂、前臂、大腿、小腿等运动单元应挂在对应骨骼下。
> - 优先使用本文列出的方块材质；任意纯色使用已有公共颜色库的 itemModel 引用。
> - 未提供真实资源包时，不虚构自定义贴图、物品模型或声音资源名。需要外部资源的部件应改用现有方块/颜色库，或先说明缺少资源。
> - 动画关键帧保存绝对局部姿态，不是位移增量。文件内时间单位为秒，20 tick = 1 秒。
> - 基础位置写在部件/组中；动画变化写在 animations。不要仅为摆放默认位置而创建动画。
> - 使用本文规定的显隐、定格、文字样式和骨骼格式，不添加自行发明的字段。
> - 输出前检查全局 ID 唯一、父级存在且无循环、轨道目标存在、时间严格递增，以及全部数值和数量限制。

建议给 AI 同时提供：模型名称、外形描述、总高度（方块）、朝向、需要的动画及持续时间、是否允许依赖公共颜色资源包。

可直接复制的需求模板：

```text
请严格按照随附 AI_MODEL_SPEC.md 生成 Display Custom JSON v7。
文件名和 name：my_character
外形：在这里描述外形、配色和细节
总高度：2 个方块，脚底位于局部 Y=0，正面朝局部 +Z
结构：为头、左右上臂/前臂、左右大腿/小腿建立嵌套骨骼
动画：idle 2 秒循环；wave 2 秒循环；appear 1 秒单次
资源条件：只使用内置方块，不依赖额外资源包
要求：可导入网页编辑器继续修改；默认姿态完整；最终仅输出 JSON
```

## 2. 顶层结构与硬性限制

| 字段 | 类型 | 规则 |
| --- | --- | --- |
| version | 整数 | 常规模型为 7，按所用字段升级到 v8–v12 |
| name | 字符串 | 匹配 `[a-z0-9_-]{1,48}`，必须与 `.json` 文件名一致 |
| parts | 数组 | 必填，至少一个展示部件 |
| groups | 数组 | 可省略，组与骨骼的数量和嵌套深度无固定上限 |
| animations | 对象 | 可省略，包含命名动画 |

插件不设模型 JSON 文件大小上限。JSON 不允许注释、尾随逗号、NaN、Infinity、重复对象键。可选字段不用时省略，不填写空字符串或 null。

部件和组/骨骼的 `id` 共用一个唯一命名空间，匹配 `[a-zA-Z0-9_-]{1,48}`。推荐全小写加下划线。`constructor`、`prototype`、`__proto__` 禁止用作 ID 或动画名。

不要生成旧字段 `color`、`playback`、`swing`、`phase`。它们不是新模型的配色或播放方案；当前命令一次只播放一个明确指定的动画。

## 3. 坐标、尺寸与旋转

所有三维数组按 `[X, Y, Z]` 排列。1 单位 = 1 个 Minecraft 方块。

建议建模约定：Y 向上、脚底 Y=0、模型正面朝局部 +Z；从模型正面观察时，+X 位于画面右侧。这里是模型局部坐标，生成后还会受玩家身体水平朝向和 head 标签视角影响，不能直接当作固定世界方向。

| 字段 | 含义 | 每轴范围 |
| --- | --- | --- |
| position | 相对父级的局部位置；没有父级时相对模型原点 | -32…32 |
| rotation | XYZ 欧拉角，单位是度，不是弧度 | -360…360 |
| scale | 局部缩放；方块/公共颜色立方体对应三轴尺寸 | 0.01…16 |

每个数组必须恰好有三个有限数字。尺寸不能为零或负数；隐藏请使用关键帧 `visible: false`。

普通部件矩阵为 `T(position) × Rx × Ry × Rz × S`。组/骨骼有支点时为：

```text
M_world = M_parent × T(position) × T(pivot) × Rx × Ry × Rz × S × T(-pivot)
```

这与 Three.js 的 XYZ 欧拉角和服务端 JOML rotateXYZ 一致。不要把它替换为另一个软件的默认欧拉顺序。单轴例子：绕 Z 正向 90° 时，局部 +X 转到 +Y；绕 Y 正向 90° 时，局部 +Z 转到 +X。

`rotation: [0,0,0]` 到 `[0,360,0]` 会做完整一圈；`[0,350,0]` 到 `[0,10,0]` 会沿数值减小方向转 340°，不会自动选最短路径。

### 原点与锚点

- block：position 是立方体中心，scale 是三轴尺寸。底部贴地的 1×1×1 方块应放在 Y=0.5。插件内部处理原生方块角点补偿，AI 不要再减 0.5。
- 公共颜色立方体 item：position 也是颜色立方体中心，scale 对应尺寸。
- 原版物品和任意外部 itemModel：position 使用该物品原生模型锚点，scale 是倍率，实际尺寸由资源模型决定，不能假定都是 1×1×1。
- text：使用原生文字锚点，固定朝向，rotation 控制其方向，scale 是文字倍率。网页文字字体/尺寸为近似预览，游戏效果需实测。

组的父级缩放会影响后代位置和尺寸。需要旋转或 IK 的骨骼祖先推荐始终 `scale: [1,1,1]`，把长宽高变化放在挂载部件上。编辑器世界旋转和 IK 要求相关祖先等比且无剪切。

## 4. parts：三种展示部件

所有部件都填写：id、type、material、position、rotation、scale。`material` 即使在 item/text 中也建议保留 `IRON_BLOCK`，它是有效的兼容/回退方块标识，不代表 item/text 的颜色。

`group` 可选，引用顶层 groups 中某节点的 id。只能引用组/骨骼，不能引用另一个 part。没有父级请省略 group。

### 4.1 block

`type: "block"`。不填写 itemModel、itemMaterial、text、textStyle。

为了同时通过网页编辑器和服务端校验，material 使用下面 20 种之一：

```text
WHITE_CONCRETE ORANGE_CONCRETE MAGENTA_CONCRETE LIGHT_BLUE_CONCRETE
YELLOW_CONCRETE LIME_CONCRETE PINK_CONCRETE GRAY_CONCRETE
LIGHT_GRAY_CONCRETE CYAN_CONCRETE PURPLE_CONCRETE BLUE_CONCRETE
BROWN_CONCRETE GREEN_CONCRETE RED_CONCRETE BLACK_CONCRETE
IRON_BLOCK GOLD_BLOCK SEA_LANTERN GLASS
```

方块没有直接 RGB 着色字段；例如想要任意粉色长方体，应使用公共颜色立方体 item，而不是在 block 上添加 color/tint。

### 4.2 item

`type: "item"`。`itemMaterial` 是真实 Minecraft 物品的 Bukkit Material 名称，例如 PAPER、DIAMOND_SWORD、DIAMOND、APPLE、BOOK；默认 PAPER。它必须实际存在且不是空气。

`itemModel` 可选，存在时覆盖物品显示模型。插件接受的格式严格为：

```text
[a-z0-9_-]+:[a-z0-9_-]+(?:/[a-z0-9_-]+)*
```

例如 `display_custom:colors/ff8800`。不加 `assets/`、`items/`、`.json`，不用文件绝对路径，不写资源键中的 `#`，当前引用校验不接受点号。

颜色资源包 v1.1 支持全部 16,777,216 种 RGB 颜色。模型键使用 `display_custom:colors/rrggbb`，例如 `display_custom:colors/123abc`。每个通道接受任意两位小写十六进制。旧文件的 `color` 字段仍按原规则迁移。

也可使用 16 个命名别名：white、black、light_gray、gray、brown、lime、magenta、light_blue、red、orange、yellow、green、cyan、blue、purple、pink。

公共颜色物品通常使用 PAPER 载体。新色号需要 Display Custom 0.2.1 和客户端的 `display-custom-colors-1.1.zip`。插件把超出旧 4096 色范围的模型键转换成共享模型 `display_custom:colors/rgb`，并将 RGB 值写入物品组件的第 0 个颜色项。旧色号与命名别名仍可直接引用。

外部图片/模型必须有真实资源包中的物品定义、模型和贴图，不能只凭 JSON 引用生成图片。它们分别位于 `assets/<namespace>/items/`、`models/`、`textures/`。只有已经提供该资源包及合法资源键时，AI 才应引用它。资源 PNG 本身不写入模型文件。

### 4.3 text

`type: "text"`，必须提供 `text` 纯字符串，最多 1024 个 UTF-16 字符、16 个显式行。换行写 JSON 转义 `\n`；不解析 MiniMessage、HTML 或 JSON 聊天组件。不要设置 itemModel/itemMaterial。

`textStyle` 可选；字段及默认值如下，不支持表外字段：

| 字段 | 类型 / 范围 | 默认值 |
| --- | --- | --- |
| color | `#RRGGBB` 字符串，允许任意 RGB | #ffffff |
| opacity | 整数 0–255，越大越不透明 | 255 |
| backgroundColor | `#RRGGBB` 字符串 | #000000 |
| backgroundOpacity | 整数 0–255 | 0 |
| shadow | 布尔值 | true |
| seeThrough | 布尔值 | false |
| alignment | left / center / right | center |
| lineWidth | 整数 1–1000，原生文字换行宽度 | 200 |
| bold | 布尔值 | false |
| italic | 布尔值 | false |

注意 opacity 的 1 表示 1/255，不表示完全不透明；完全不透明用 255。文字颜色不使用公共颜色库，也不需要额外资源包。文字样式中的 color 与已废弃的部件顶层 color 是不同字段。

## 5. groups：嵌套组和骨骼

每个节点填写 id、position、rotation、scale，可选 group、kind、pivot、length：

| 字段 | 规则 |
| --- | --- |
| group | 父组/骨骼 ID；根节点省略 |
| kind | group 或 bone；省略等同普通组 |
| pivot | 局部旋转支点，三个 -32…32 数字，默认 [0,0,0] |
| length | 骨骼长度，0.01–32，默认 1 |

骨骼沿自己的局部 **+Y**，基点为 pivot，末端为 `pivot + [0,length,0]`；之后整体应用节点矩阵。推荐骨骼 pivot 为零，关节位置放在 position。子骨骼基点可设为父骨骼末端，例如父长 0.4，则子 position 设为 [0,0.4,0]。

组和骨骼只是变换节点，没有显示实体，也没有自动几何。length 只定义骨骼辅助线及 IK 末端，**不会自动拉长部件或自动连接父子**。需要为每根可见肢体单独创建 part 并挂载。

例如一根沿 +Y 的 0.4 方块长手臂骨骼，可挂一个 position=[0,0.2,0]、scale=[0.12,0.4,0.12] 的 block。父子骨骼连接依赖明确的 group 和 position。

节点数量和嵌套深度无固定上限。禁止自身父级、循环和不存在的父级。不要使用骨骼权重、网格顶点、bindPose、inverseBindMatrix 等本协议没有的字段。

IK 是编辑器中把目标求解为骨骼旋转的操作。JSON 只保存最终 TRS/关键帧，不保存 IK 目标、约束、求解器或运行时跟随配置。AI 想生成 IK 效果，应直接生成求解好的关节旋转帧。

## 6. animations：命名动画与关键帧

animations 是对象，键为动画名称，匹配 `[a-z][a-z0-9_-]{0,47}`。动画必须包含 duration、loop、tracks。

| 字段 | 规则 |
| --- | --- |
| duration | 秒，0.1–120 |
| loop | 必填布尔值 |
| interpolation | 可选 linear / step，默认 linear |
| tracks | 对象，键为已经存在的 part 或 group/bone ID |
| sounds | 可选声音事件数组 |

每条存在的轨道至少需要一帧，不需要轨道时省略对应键。

### 6.1 帧格式与时间

每帧必须有 time、position、rotation、scale；可选 visible、interpolation、text、textStyle。

- time 是秒，范围 [0,duration]，同一轨道内严格递增，禁止重复时间。推荐使用 0.05 秒的整数倍，与游戏 tick 对齐。
- 每帧 TRS 均为相对父级的**绝对局部姿态**，不是相对基础姿态或前帧的增量。
- 位置、角度和尺寸不能只写某一轴；每帧三个数组都完整填写。
- 无轨道的目标使用基础姿态；有轨道时首帧之前保持首帧 TRS，末帧之后保持末帧 TRS。不会自动插入基础姿态。
- 循环在精确 duration 回到时间 0；要检查末帧可暂停拖动时间轴。循环动作建议首尾姿态一致。
- 停止命令恢复基础姿态；单次动画自然结束则保持末帧。
- 多个命名动画可以保存在一个文件中，但当前每个实例一次播放一个动画，绑定实例按玩家状态标签自动选择单个动画，不混合动画。

连续段逐轴线性插值，不使用贝塞尔、缓入缓出、四元数最短路径。不要输出 easing、curve、fps、tickTime 等自定义字段。要逼近复杂运动，可增加中间帧，但不必每游戏 tick 都生成一帧。

### 6.2 定格与混合过渡

动画的 interpolation="step" 让所有轨道默认定格。帧上的 interpolation 可覆盖动画默认设置，并且只控制**该帧到下一帧**。

- linear：从当前帧姿态连续变化到下一帧。
- step：保持当前帧姿态，到下一帧时间立即跳变。
- 省略帧 interpolation：跟随动画，不是继承上一帧的设置。

例如 0 秒 X=0、1 秒 X=2，0 帧 step，则 [0,1) 内一直 X=0，1 秒变成 X=2。没有下一帧的末帧，其 interpolation 不产生后续区间。

### 6.3 显示与消失

关键帧 `visible` 是布尔值，只写在帧里，不写在 part/group 基础定义中。

默认显示；每个目标保持最近一个显式 visible 事件，直到下一个事件。第一个显隐事件之前仍是显示。它不随 TRS 插值渐变。

祖先任意一个组隐藏时，所有后代隐藏，子节点 visible=true 无法覆盖父级隐藏。要控制整个模型，请建一个根组 rig，让全部部件/骨骼归属其后代，再给 rig 记录显隐帧。要从一开始隐藏，必须在 time=0 写 visible=false。stop 后恢复显示。

显隐不删除实体，也不停止动画/声音时钟。颜色渐变和淡出用文字 textStyle.opacity，不用 visible。

### 6.4 文字关键帧

只有 text 部件的帧可以包含 text 或 textStyle；组、骨骼、block、item 轨道不能携带这些字段。即使只改文字，帧也要有完整 TRS。

- text 在事件时间跳变，省略时保持最近文字内容，起点使用基础 text。
- textStyle 的 color、backgroundColor 逐 RGB 通道插值，opacity、backgroundOpacity 插值为整数。
- shadow、seeThrough、alignment、lineWidth、bold、italic 在样式事件时间跳变。
- 当前区间设为 step 时，文字颜色/透明度也保持后跳变。
- 首个样式事件晚于 0 秒时，0 秒使用基础文字样式。

重要：提供 textStyle 时，未写的样式字段会补为**协议默认值**，不是自动继承基础样式或上一帧。所以建议每个样式事件都输出完整的 10 个字段。

### 6.5 声音事件

每个事件写 time、sound，可选 volume、pitch：

| 字段 | 规则 |
| --- | --- |
| time | 秒，0…duration；建议按时间排序 |
| sound | 命名空间声音事件键，如随附测试包的 display_custom_test:chime |
| volume | 0…4，默认 1 |
| pitch | 0.5…2，默认 1 |

声音键匹配 `[a-z0-9_.-]+:[a-z0-9_./-]+`。它是声音**事件名**，不是 `.ogg` 路径。自定义事件需客户端真实资源包的 sounds.json 与音频资产；JSON 不能凭空创建声音。未提供声音资源清单时，建议省略 sounds。

倍速作用于动作、文字和声音事件触发时刻，不自动改变音高。声音从模型生成原点播放；已开始的一次声音不会被 stop 截断。定格模式不会改变声音事件的触发规则。

## 7. 可直接使用的完整例子

### 7.1 最小静态模型：simple_cube.json

不依赖资源包。

```json
{
  "version": 7,
  "name": "simple_cube",
  "parts": [
    {
      "id": "body",
      "type": "block",
      "material": "CYAN_CONCRETE",
      "position": [0, 0.5, 0],
      "rotation": [0, 0, 0],
      "scale": [1, 1, 1]
    }
  ]
}
```

### 7.2 骨骼、整圈旋转、显隐、定格与文字：ai_reference.json

不依赖资源包。整个模型挂在 rig 下；上臂和前臂为相连的 +Y 骨骼。四个动画分别独立播放：turn 整圈转动、appear 显隐、stop_motion 定格动作、label_fade 改变文字并淡出。

```json
{
  "version": 7,
  "name": "ai_reference",
  "groups": [
    {"id":"rig","kind":"group","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]},
    {"id":"upper_arm","kind":"bone","group":"rig","position":[0,0.6,0],"rotation":[0,0,-30],"scale":[1,1,1],"pivot":[0,0,0],"length":0.5},
    {"id":"forearm","kind":"bone","group":"upper_arm","position":[0,0.5,0],"rotation":[0,0,0],"scale":[1,1,1],"pivot":[0,0,0],"length":0.4}
  ],
  "parts": [
    {"id":"base","type":"block","material":"GRAY_CONCRETE","group":"rig","position":[0,0.1,0],"rotation":[0,0,0],"scale":[0.6,0.2,0.6]},
    {"id":"upper_mesh","type":"block","material":"CYAN_CONCRETE","group":"upper_arm","position":[0,0.25,0],"rotation":[0,0,0],"scale":[0.14,0.5,0.14]},
    {"id":"lower_mesh","type":"block","material":"WHITE_CONCRETE","group":"forearm","position":[0,0.2,0],"rotation":[0,0,0],"scale":[0.12,0.4,0.12]},
    {"id":"label","type":"text","material":"IRON_BLOCK","group":"rig","position":[0,1.8,0],"rotation":[0,0,0],"scale":[0.7,0.7,0.7],"text":"READY","textStyle":{"color":"#ffffff","opacity":255,"backgroundColor":"#000000","backgroundOpacity":0,"shadow":true,"seeThrough":false,"alignment":"center","lineWidth":200,"bold":false,"italic":false}}
  ],
  "animations": {
    "turn": {
      "duration":4,"loop":true,"interpolation":"linear",
      "tracks":{"rig":[
        {"time":0,"position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]},
        {"time":4,"position":[0,0,0],"rotation":[0,360,0],"scale":[1,1,1]}
      ]}
    },
    "appear": {
      "duration":2,"loop":false,
      "tracks":{"rig":[
        {"time":0,"position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1],"visible":false},
        {"time":0.5,"position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1],"visible":true},
        {"time":1.5,"position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1],"visible":false}
      ]}
    },
    "stop_motion": {
      "duration":2,"loop":true,"interpolation":"step",
      "tracks":{"forearm":[
        {"time":0,"position":[0,0.5,0],"rotation":[0,0,0],"scale":[1,1,1]},
        {"time":0.5,"position":[0,0.5,0],"rotation":[0,0,60],"scale":[1,1,1]},
        {"time":1,"position":[0,0.5,0],"rotation":[0,0,20],"scale":[1,1,1],"interpolation":"linear"},
        {"time":1.5,"position":[0,0.5,0],"rotation":[0,0,60],"scale":[1,1,1]},
        {"time":2,"position":[0,0.5,0],"rotation":[0,0,0],"scale":[1,1,1]}
      ]}
    },
    "label_fade": {
      "duration":2,"loop":false,"interpolation":"linear",
      "tracks":{"label":[
        {"time":0,"position":[0,1.8,0],"rotation":[0,0,0],"scale":[0.7,0.7,0.7],"text":"START","textStyle":{"color":"#ff5555","opacity":255,"backgroundColor":"#000000","backgroundOpacity":0,"shadow":true,"seeThrough":false,"alignment":"center","lineWidth":200,"bold":false,"italic":false}},
        {"time":2,"position":[0,1.8,0],"rotation":[0,0,0],"scale":[0.7,0.7,0.7],"text":"END","textStyle":{"color":"#5555ff","opacity":0,"backgroundColor":"#000000","backgroundOpacity":0,"shadow":true,"seeThrough":false,"alignment":"center","lineWidth":200,"bold":false,"italic":false}}
      ]}
    }
  }
}
```

label_fade 的 END 文字在末帧完全透明，所以游戏中不可见；若希望看见结尾文字，把末帧 opacity 改为 255 或另加一个停留事件。

### 7.3 公共颜色与原版物品：ai_items.json

红色立方体依赖公共颜色包；普通钻石不依赖自定义资源包。

```json
{
  "version":7,
  "name":"ai_items",
  "parts":[
    {"id":"red_cube","type":"item","material":"IRON_BLOCK","itemMaterial":"PAPER","itemModel":"display_custom:colors/ff0000","position":[0,0.5,0],"rotation":[0,0,0],"scale":[1,1,1]},
    {"id":"gem","type":"item","material":"IRON_BLOCK","itemMaterial":"DIAMOND","position":[1.2,1,0],"rotation":[0,0,0],"scale":[0.7,0.7,0.7]}
  ]
}
```

## 8. 最终自检清单

1. JSON 能解析，version=7，name 与文件名一致。
2. parts 非空；ID 在两数组中全局唯一。
3. 所有 group 引用都存在且指向 groups；没有循环。不要写 parent、children 等替代字段。
4. 所有部件、节点、帧的 TRS 均为完整三元数组，数字在范围内，角度单位为度。
5. 骨骼 +Y 长度、子节点连接位置、肢体中心与几何长度一致；骨骼缩放尽量保持 [1,1,1]。
6. type 只有 block/item/text；itemModel 仅用于 item；text/textStyle 仅用于 text。
7. material 使用编辑器内置 20 种之一；itemMaterial 是实际有效物品。
8. 公共颜色键已量化，外部引用有真实资源；没有顶层 color、虚构贴图或运行时 IK 字段。
9. 动画名合法，duration 和 loop 必填，tracks 的目标存在，每条至少一帧。
10. 同轨道 time 严格递增且不超过 duration；时间是秒，姿态是绝对局部值。
11. 显隐只写在帧上；从一开始隐藏需 time=0；整体隐藏控制根组。
12. step/linear 属于当前帧到下一帧；完整转圈用 0→360，循环首尾不要意外跳变。
13. 文字样式透明度使用 0–255；样式帧最好完整填写，避免缺失字段被重置为默认值。
14. 不输出未知字段、注释、示意占位符或省略的数组。完成后导入网页编辑器预览并导出一次，检查警告和外观。

## 9. 文件使用与范围

保存 UTF-8 `.json`，导入 Display Studio 继续编辑。服务器放入 `plugins/DisplayCustom/models/`，执行 `/dc reload`，再 `/dc spawn <name>`。修改文件后已有实例保留旧定义，需重新生成实例。

```text
/dc spawn ai_reference
/dc modelinfo ai_reference
/dc play <返回的实例ID> turn 1
/dc play <返回的实例ID> appear 1
/dc play <返回的实例ID> stop_motion 1
/dc play <返回的实例ID> label_fade 1
/dc stop <实例ID>
```

动画名称、倍速均必填，倍速 0.05–20；后一次 play 替换前一次动画，不叠加。spawn 原点取玩家位置，身体取水平 bodyYaw，head 标签单独接受视角。use 实例跟随玩家与状态，takeoff 卸载。放置实例和玩家绑定由插件持久化，恢复后动画从头播放。

本协议没有任意网格、蒙皮、碰撞、伤害、AI 行为、实时 IK 目标、自动材质/音频下载。不要在生成文件中假定这些能力存在。资源渲染、光照和文字最终观感以 Minecraft 客户端为准。

维护时核对 `scripts/model/` 下的模型校验、动画和组矩阵，以及 Java 的 `Model.java` 和 `DisplayCustomPlugin.java`。

## 10. JSON v7 附加信息与绑定


插件和编辑器版本 0.11.1，Paper 26.3 / Java 25。兼容 JSON v1–v6。包含附加信息或标签的新文件使用 `version: 7`，旧插件无法读取。

### 使用

更新 JAR 并重启，编辑器使用新版 dist。`/dc modelinfo <模型名称>` 替代已移除的 `/dc animations`，显示附加信息、动画时长/循环/标签/轨道/帧数、状态映射、元素类型数量、骨骼父级/长度/后代元素/动画使用数。

`/dc use <模型名称> [玩家]` 为自己或指定在线玩家绑定模型，`/dc takeoff` 卸载。自动按实际位移、疾跑标记、潜行、离地、乘坐实体、游泳、飞行、睡眠切换动画。坐姿按乘坐载具/座椅实体识别；仅改变视觉的其他插件坐姿需要其额外对接。命令权限见 [精简开发手册](DEV_GUIDE.md)。

绑定默认让本人看到原版身体，其他玩家看到自定义模型。本体使用隐身标志保留攻击判定。本人可用 `/dc showmemodel` 切换。下线或死亡保留绑定记录，重连或重生后恢复。卸载及删除行为见 [精简开发手册](DEV_GUIDE.md)。

放置实例只在生成时采集视角；绑定实例每 tick 更新位置和视角。身体跟随水平 bodyYaw，保持连续角度，东南西北均正确朝向，不量化为四个 90° 档位。身体不受 pitch 影响。模型本身的动画倾斜仍会保留。

### 附加信息

顶层 `name` 仍是文件名和命令 ID；`info.name` 为可含中文的显示名称。

```json
"info": {
  "name": "模型显示名称",
  "author": "作者",
  "description": "模型介绍",
  "contact": "联系方式",
  "copyright": "版权和使用许可"
}
```

全部可省略，值必须为字符串。长度上限依次为 128、128、2048、256、1024 字符；允许换行和制表符，不允许其他控制字符或 § 格式码。编辑器左侧「模型附加信息」填写。

### 部位标签

parts 和 groups 都可填写 `"tags":["head"]`。每节点最多一个标签：`body`、`head`、`arm`、`leg`、`foot`。推荐在完整头部根骨骼标记 head，头发、眼睛、附件放在其后代，以颈部 position + pivot 为旋转支点。其余骨骼按身体部位标记。

全部节点继承身体水平朝向；head 在最外层 head 节点增加相对身体的 yaw 与视角 pitch，后代重复 head 不会叠加旋转。头部标签应置于中立、等比缩放的颈部骨骼，祖先不要设置任意非均匀缩放；动画可在后代做额外摆动。未标 head 的旧模型仍能绑定，但没有独立头部视角。

### 动画标签

在每个动画中填写 `"tags":["walk"]`，也可把 walk、run 分配给同一动画。同一状态标签可分配给多个动画，游戏自动选择模型文件中排在最前的匹配动画。「动画触发」对话框会提示重复绑定。

| 标签 | 玩家状态 |
| --- | --- |
| stand | 站立 |
| sit | 乘坐实体 |
| walk / run | 地面行走 / 疾跑 |
| sneak / sneak_walk | 潜行静止 / 潜行移动 |
| climb | 玩家接触可攀爬方块 |
| jump / fall | 离地上升 / 下落 |
| swim / fly / sleep | 游泳 / 飞行或滑翔 / 睡眠 |

优先级：睡眠、乘坐、飞行、游泳、攀爬、离地、潜行、地面移动、站立。先查标签，再查同名动画；stand 还兼容旧 idle 名称。run 缺失回退 walk；sneak_walk 回退 sneak、walk；fall 回退 jump；最终回退 stand/idle，再没有则基础姿态。

仅在选中动画改变时重置时间；循环动画持续循环，单次动画播完保持最后一帧至状态变化。绑定模型的 play/stop 被禁止，手动测试请另用 spawn。跳跃的真实高度由玩家位置提供，绑定用 jump 动画建议只弯曲四肢、不再整体上移，以免重复跳高。坐姿建议只调整骨骼，不改变根位置。

自定义模型资源包需由客户端启用。启用公共颜色资源包后，可用 `/dc use whale_girl` 验证状态和视角。

Paper API 依据：[LivingEntity 身体朝向](https://jd.papermc.io/paper/26.3/org/bukkit/entity/LivingEntity.html#getBodyYaw())、[Player 插件作用域显示控制](https://jd.papermc.io/paper/26.3/org/bukkit/entity/Player.html#hideEntity(org.bukkit.plugin.Plugin,org.bukkit.entity.Entity))。


0.10.1 睡眠按床头/床尾和床方向放置实例，原点为床尾中心、床面高度；睡眠动画应让模型从原点沿局部 -Z 躺向床头，面向上，调整根节点高度以贴合床面。睡眠时头部不跟随视角。`climb` 在服务器判定玩家接触可攀爬表面时优先于跳跃/下落，静止贴梯也会播放该动作。


0.11.1：`/dc use <模型名称> [玩家]` 可给指定在线玩家设置模型。使用可选参数需要同时拥有 `displaycustom.use` 和 `displaycustom.use.others`（后者默认 OP）；`displaycustom.admin` 拥有全部权限。即使显式指定自己也需要 others 权限；省略玩家仍为自己设置。控制台必须提供完整玩家名。目标玩家无需具备 use 权限即可被管理员设置，绑定保存到目标玩家 UUID。卸载自己的模型仍需 use 权限。

## 11. JSON v8 物品动作与左右手占位符

使用以下任一字段时，顶层写 `"version": 8`。普通 v7 模型可继续使用。

- 动画可写 `"itemUse":{"state":"charge","items":["example:longbow","minecraft:bow","#bow"]}`。状态为 `hold` 握持、`charge` 蓄力、`use` 使用。每个状态与选择键的组合最多对应一个动画。匹配优先级为自定义 `item_model` ID、原版物品 ID、类别、通配符 `*`。类别为 `#sword #spear #axe #trident #mace #shield #pickaxe #fishing_rod #bow #elytra #crossbow #other`。
- 物品部件可写 `"heldItem":"left"` 或 `"heldItem":"right"`，每侧最多一个。需要 `type:"item"`，并省略静态 `itemModel`。挂在对应的手臂或前臂骨骼后，按该侧原版第三人称手持变换调整局部位置、旋转和缩放，可参照 `whale_girl` 的握点。
- 可在 `itemUse.state` 为 `use` 时用 `display_custom:default_swing` 或 `display_custom:default_interact` 声明默认挥挖和交互动画。这两个事件选择键不需要资源包。空手也能触发。物品挥动和方块右键先匹配专属物品或类别，再匹配事件选择键，最后回退到非空物品的 `*`。右键实体只使用默认交互，避免误播攻击。
- 以右手为参考制作动作，左手触发时镜像 `left_`、`right_` 骨骼轨道。只给动作需要控制的骨骼添加轨道，以保留走跑等基础状态。

## 12. JSON v9 并行与长矛计时

使用下列字段时，顶层设置 `"version": 9`。

- 动画 `"parallel": true` 叠加到基础动作，只接管自身轨道。设为 `false` 时独占模型，其余部件取默认姿态。省略时沿用旧行为，物品动作并行，其他动画独占。
- 非循环蓄力动画可设置 `"itemUse":{"state":"charge","items":["#spear"],"timing":"kinetic"}`。按三等份编排长矛前指、竖起抖动、矛尖放低。游戏按实际物品三段有效期伸缩，超时或松手退出。

### 受伤事件标签

JSON v9 可为一段动画设置 `"tags":["hurt"], "loop":false, "parallel":true`。绑定玩家实际受伤时播放一次，只覆盖该动画有轨道的节点。在脸部表情轨道使用 `visible` 和 `step` 可立即切换表情，未覆盖的移动及物品使用轨道继续运行。

## 13. JSON v10 骨骼摆动物理

设置顶层 `"version": 10`，在要摆动的组或骨骼节点上添加以下字段。将发束、饰品等部件挂在此节点下，旋转支点对准它与父级相接的位置。只想让单个部件摆动时，可以为它单设一组。

```json
"physics": {"frequency": 2.5, "damping": 0.7, "response": 4, "maxAngle": 15}
```

| 字段 | 范围 | 含义 |
| --- | --- | --- |
| `frequency` | 0.5–6 | 回弹频率，单位 Hz |
| `damping` | 0.2–2 | 阻尼比，值越大越快抑制来回振荡 |
| `response` | 0.1–45 | 支点每移动 1 方块/秒所产生的目标摆角，单位度 |
| `maxAngle` | 1–45 | 局部 X、Z 上的单轴额外角度上限，单位度 |
| `fallResponse` | 0–45，可省略（默认 0） | 支点每向下移动 1 方块/秒所产生的额外局部 X 轴上扬角。适合初始朝下的发束和披风 |
| `gravity` | 0–1，可省略（默认 0） | 局部 −Y 轴向模型竖直向下方向修正的比例。用于让长发等部件在父级倾斜时仍向下垂 |
| `frontDrape` | 0–1，可省略（默认 0） | 最近的带 `look` 的祖先抬头时，额外施加到俯仰轴的下垂比例，转向肩部的一侧会减弱修正 |

服务端从支点的水平位移计算惯性，开启 `fallResponse` 时也会采样向下速度。摆动叠加在采样后的局部旋转上，停稳后回归关键帧姿态。把发束骨骼挂在 `head` 下并将支点放在发根，发根便会随头骨的完整变换移动，发梢围绕支点摆动。嵌套的发梢会继承发根的摆动，并可用独立参数做更轻微的跟随。

开启 `gravity` 或 `frontDrape` 时，即使支点停止移动，当前姿势仍会产生下垂修正。修正在骨骼支点周围执行，随后叠加惯性摆动并求解碰撞。两项可在网页编辑器的「摆动物理」中设置，也可通过 Blockbench 的节点 JSON 编辑。

网页编辑器在组选中后提供「摆动物理」设置。播放动画可预览骨骼随关键帧位移产生的摆动，也可点「测试摆动」模拟移动、转身和停步。预览使用与 Paper 相同的弹簧参数，以 20 tick/秒更新。Blockbench 在「编辑 → Display Custom 属性」的选中节点 JSON 中编辑 `physics`。

### JSON v15 布料与发束的骨骼碰撞

在身体、背部或肩膀组设置 `collider`，再在披风或发束骨骼的 `physics.contact` 中引用对应的组 ID。碰撞盒随姿态旋转、位移和缩放，会响应关键帧及所属组的视角跟随。身体碰撞盒所在组及其祖先不能启用摆动物理。

身体组（示例 ID 为 `torso`）的附加字段

```json
"collider": {"center": [0, 0, 0], "size": [0.52, 0.76, 0.36]}
```

披风骨骼的附加字段

```json
"physics": {
  "frequency": 2.5, "damping": 0.65, "response": 7, "maxAngle": 45, "fallResponse": 13,
  "contact": {
    "targets": ["torso"],
    "points": [[-0.21, -0.27, 0.022], [0, -0.65, 0.022], [0.21, -0.65, 0.022]],
    "margin": 0.012,
    "turnResponse": 16
  }
}
```

| 字段 | 范围和用途 |
| --- | --- |
| `collider.center` | 碰撞盒在身体组局部坐标里的中心，三个数各 −32–32 方块 |
| `collider.size` | X、Y、Z 轴的完整尺寸，各 0.01–32 方块 |
| `contact.targets` | 至少一个带碰撞盒的组 ID，不可重复 |
| `contact.points` | 至少一个发束或披风骨骼的局部坐标，三个数各 −32–32 方块。按部件实际坐标测量，适合放在靠身体一面的边缘和末端 |
| `contact.margin` | 碰撞盒每侧扩出的留隙，0–1 碰撞盒局部方块 |
| `contact.turnResponse` | 骨骼朝向变化产生的侧甩强度，0–45 度摆角每弧度/秒，同时产生向外甩开的摆角。发束可由转头触发，披风可由转身触发 |

可以沿长发或下摆串联多段摆动骨骼，每段单独设置探测点。碰撞按探测点和盒体近似，点与点之间的网格或两条发束之间可能仍有交叠。遇到挤进身体的关键帧时，求解器会尝试在 `maxAngle` 内寻找可用角度。可通过调整支点、静止姿势和探测点来处理超出可摆范围的重叠。装饰显隐独立于碰撞设置。

在网页编辑器选中身体组后编辑「本体碰撞盒」。选中布料或发束组后启用「摆动物理」和「布料与头发碰撞」。打开「骨骼」可查看青色碰撞盒和橙色探测点。导入[披风与发束测试模型](examples/bone_collision_demo.json)，播放 `lean` 检查披风碰到身体时的角度调整，或点「测试摆动」模拟移动、转一圈、坠落和停稳。Blockbench 可在「Display Custom 属性」编辑这两个 JSON 字段。游戏中把新版范例放进模型目录，执行 `/dc reload` 后重新用 `/dc use bone_collision_demo` 绑定。

## 14. JSON v11 部件自发光

在 `parts` 中给选中的部件设置 `"emissive": true`，并将顶层版本设为 `"version": 11`。例如用 `"type":"item", "itemModel":"display_custom:colors/44dddd", "emissive":true` 制作青色发光斑点。部件在暗处也保持亮度，周围方块仍由游戏世界的光照决定。省略该字段或设为 `false` 时使用环境光。

Display Studio 在「展示类型」下提供「自发光」复选框。Blockbench 可在「Display Custom 属性」的部件 JSON 中编辑。

## 15. JSON v12 动作菜单

顶层设为 `"version": 12`，用 `actionMenu` 定义菜单。内置苦力怕娘演示了动作播放、停止以及背包显隐。客户端需启用角色专用资源包。[creeper_girl.json](../src/main/resources/models/creeper_girl.json)

| 字段 | 用途 |
| --- | --- |
| `mode` | 默认界面，`chest` 或 `dialog`，省略时用箱子 |
| `title`、`description` | 菜单标题为文本对象，说明为文本对象数组 |
| `pageSize` | 箱子菜单的每页选项数，1–45，默认 45。原生对话框一次列出当前层的所有选项，使用客户端滚动条 |
| `initiallyHidden` | 创建实例时隐藏的部件或组 ID |
| `entries` | 选项数组。子菜单继续写 `entries`，执行按钮写 `events` |

文本对象包含 `text`，可选 `color`（`#RRGGBB`）、`bold`、`italic`、`underlined`、`strikethrough`。选项用 `label` 和 `description` 配置按钮名和说明。可选 `when` 检查正在播放的 `animation`、处于菜单显示状态的部件或组 `visible`，或整模型的 `modelVisible` 布尔值。所有给出的条件都满足时，打开页面会显示 `activeLabel`、`activeDescription`。

`icon.material` 使用 Bukkit 大写物品名。箱子按钮支持 `icon.itemModel` 和 `icon.glint`。原生对话框按钮用文字前的图集图标，可用 `icon.sprite`、`icon.atlas` 指定资源包图标，例如 `"sprite":"minecraft:item/diamond","atlas":"minecraft:items"`。普通材质默认从原版图集推导。

| 事件 | 参数与行为 |
| --- | --- |
| `play` | `animation` 为本模型动画名，可选 `speed` 设定 0.05–20 倍速 |
| `stop` | 停止菜单播放的绑定模型动作，或停止放置实例的动作 |
| `show`、`hide`、`toggle` | 可选 `target` 为部件或组 ID，省略时作用于整个模型 |
| `outfit` | `show` 和 `hide` 为部件或组 ID 数组，用来切换已有服装部件 |

按钮的事件按数组顺序执行。组作用于全部后代部件。菜单显隐叠加在动画显隐之上，换装和显隐保存在当前实例。菜单层数、选项及事件数量无固定上限。

`/dc menu` 打开自己的绑定模型菜单。`/dc menu dialog` 或 `/dc menu chest` 指定界面。用 `/dc menu <实例ID> [chest|dialog]` 打开放置模型菜单，需同时拥有 `displaycustom.menu` 和 `displaycustom.play`。Display Studio 的「动作菜单」和 Blockbench 的「动作菜单 JSON」都能编辑配置。

## 16. JSON v13 自定义方块

使用 `"version": 13`，在顶层加入 `block`。范例 `block_example` 随插件安装。[范例 JSON](../src/main/resources/models/block_example.json)

| 字段 | 默认值 | 含义 |
| --- | --- | --- |
| `collision` | `true` | 在落点放一个屏障作为 1×1×1 碰撞。关闭时使用可点击的无碰撞交互实体 |
| `breakTicks` | `20` | 生存模式挖掘所需游戏刻，范围为 0–12000。创造模式可立即破坏 |
| `blastResistance` | `6` | 非负数。越高越能抵御爆炸，服务端按爆炸强度、到落点的距离和遮挡判定 |
| `itemMaterial` | `PAPER` | Bukkit 物品类型，用于承载放置物品 |
| `itemModel` | `display_custom:block_items/default` | 放置物品的外观，使用 `display_custom` 命名空间 |
| `interactAnimation` | 省略 | 右键时播放的动画，填写本模型的动画 ID |

可见几何、骨骼和关键帧解除普通模型的位置与缩放范围，仍受 Minecraft 渲染精度和可见距离影响。屏障与交互区域都只占落点一格。模型脚底应设在 Y=0，X/Z 原点为方块底面中心，正面为 +Z。方块物品放置时采用玩家的水平视角。碰撞、挖掘时间和爆炸抗性会随每次放置保存。

物品定义放在 `assets/display_custom/items/`，模型放在 `assets/display_custom/models/`，贴图放在 `assets/display_custom/textures/`。内置图标由 `display-custom-block-items.zip` 提供。Display Studio 的「自定义方块」和 Blockbench 的「自定义方块 JSON」可编辑此配置。

## 17. JSON v14 装备外观与动画组

把 [装备外观与攻击范例](examples/equipment_variants.json) 放进服务端模型目录，执行 `/dc reload` 和 `/dc use equipment_variants`。如果当前隐藏自己的模型，执行 `/dc showmemodel` 后用 F5 查看。左手持剑会显示烈焰棒，穿铁胸甲会换上外套，穿鞘翅会显示喷气背包。主手持剑挥动时可在调试面板看到 `atk1 → atk2 → atk3 → atk1`。也可以把同一个文件导入 Display Studio，在「装备外观与动画组」中编辑，或在 Blockbench 的「编辑 → Display Custom 属性」中修改两个 JSON 字段。

```json
{
  "equipmentAppearance": [
    {"slot":"left", "items":["#sword"], "item":{"material":"BLAZE_ROD"}},
    {"slot":"chest", "items":["minecraft:iron_chestplate"], "show":["armor_coat"], "hide":["shirt"]},
    {"slot":"chest", "items":["minecraft:elytra"], "show":["jetpack"]}
  ],
  "animationGroups": {
    "attack": {"trigger":"atk1", "mode":"sequence", "animations":["atk1","atk2","atk3"]}
  }
}
```

- `slot` 使用模型角色的物理左右手 `left`、`right`，或装备槽 `head`、`chest`、`legs`、`feet`。默认状态 `equipped` 表示装备或拿着就生效。手部规则可选 `state: "using"`，仅在持续使用或短时动作中生效。
- `items` 支持自定义物品的 `item_model` ID、原版物品 ID、`#sword` 等物品类别和 `*`。每个槽只应用优先级最高的一条。自定义 ID 优先于原版 ID，其次为类别和通配符。同等匹配时，正在使用的 `using` 规则优先，剩余并列按文件顺序。
- `item` 替换对应手持占位符的显示物品，需要先给模型设置 `heldItem: "left"` 或 `"right"`。可给替代物品加 `itemModel`，例如 `"display_custom:items/staff"`，玩家客户端需要对应资源包。
- `show` 和 `hide` 支持部件、组和骨骼 ID。出现在任意 `show` 列表中的部件默认隐藏，匹配规则后显示。多个装备槽同时生效时，`hide` 优先。关键帧和动作菜单仍然可以隐藏这些部件。卸下装备或换回未匹配物品后恢复默认外观。实际装备、耐久度、道具属性与物品使用动画依然基于玩家装备的原物品。
- `trigger` 填写已有动画 ID，将原动画的状态标签或物品触发规则配置在该动画上。无需给成员重复配置同一条规则。省略 `trigger` 时，可以用动作菜单、`/dc play <放置实例ID> attack 1` 或 API 按组名触发。
- `sequence` 每次触发选下一段，到末尾回到第一段。顺序独立于其他模型实例。持续行走、握持和蓄力会保留本次选中的成员，直到重新进入相应触发。换绑模型或服务器重启后，顺序重新从第一段开始。已放置模型恢复时沿用之前保存的动画成员。
- `random` 每次独立抽取，允许连续两次选中同一段。自动物品动作的成员可分别设置 `parallel`。成员省略该字段时，沿用触发动画的并行设置。

## 18. JSON v15 隐藏标签与移动方块

[显隐与移动底座测试](examples/visibility-movement-test.md) 提供潜影贝和硫方怪两份对照模型。

部件、组和骨骼的 `tags` 可以加入 `"hidden"`，并可同时保留一个部位标签，例如 `"tags": ["arm", "hidden"]`。标记组会隐藏所有子孙部件，位置和骨骼关系仍保留。动画关键帧、动作菜单和装备规则不能显示带该标签的节点或其子孙。网页编辑器可在部位标签旁勾选「不显示」。Blockbench 可在节点属性 JSON 中设置标签。

在方块模型的 `block` 对象里添加 `"movementBase": "shulker"` 或 `"movementBase": "sulfur_cube"`。重新放置以后，执行 `/dc block move <实例ID> X Y Z [朝向]`，或使用插件 API 的 `moveBlock(id, location)`。目标使用同一世界的已加载空方格。省略命令朝向时保留原朝向。实例 ID、动画设置、挖掘时间、爆炸抗性和物品组件保留，目标位置写入存档。

移动方块使用无 AI 的隐形底座和随行交互区域，可由命令或 API 控制位置。固定方块省略 `movementBase`，启用碰撞时使用原有屏障。已有固定实例需重新放置才能使用新的底座。

启用碰撞的潜影贝底座使用潜影贝本身的碰撞箱。客户端仍接收潜影贝的位置和碰撞状态，底座以实体隐身标志隐藏。活塞推动底座时，模型与交互位置跟随实体落点，新位置会写入存档。升级后，原放置实例在区块加载时迁移并清理旧屏障。

硫方怪底座可在 `block` 中加 `"sulfurPhysics": true` 启用移动和反弹。普通攻击或长矛命中会推动底座，模型与交互区域跟随底座移动，位置会定期写入存档。启用后可用潜行加普通左键挖掘。长矛命中潜影贝或硫方怪底座均不触发挖掘。更改模型的碰撞或物理配置后重新放置方块。

## 19. 骨骼独立视角跟随

在 JSON v15 的 `groups` 节点中可选填 `look`。组和骨骼都支持该属性，无需同时添加 `head` 标签。使用 `look` 时六项参数均需填写。

| 字段 | 范围 | 用途 |
| --- | --- | --- |
| `yawScale` | 0–1 | 水平视角跟随倍率 |
| `pitchScale` | 0–1 | 俯仰视角跟随倍率 |
| `maxYaw` | 0–180° | 水平视角附加转动上限 |
| `maxUp`、`maxDown` | 0–90° | 抬头、低头的附加转动上限 |
| `lift` | 0–4 | 沿父节点局部 Y 轴的抬升补偿系数 |

例如长发可设置 `"look": {"yawScale":0.18,"pitchScale":0.08,"maxYaw":13,"maxUp":1.5,"maxDown":5,"lift":0}`。角度先乘倍率，再限幅。骨骼当前动画相对默认姿态的俯仰增量会扣减同方向的可用角度。实际附加俯仰角乘入 `lift × abs(sin(pitch))`，其中正弦使用弧度。

带 `look` 的节点保留祖先的基础变换、动画与物理摆动，并单独应用自己的视角转动和抬升。父级的视角转动和抬升不会叠加到该节点。普通后代沿用所属父节点的姿态。网页编辑器在「骨骼」面板下提供「独立视角跟随」，Blockbench 可在组的属性 JSON 中编辑或保留该字段。
