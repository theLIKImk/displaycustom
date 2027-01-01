# 自定义展示实体 · Display Custom

简体中文 | [English](README.en.md)

![模型展示](/image/img3.png "模型展示")  

在插件服务器上使用方块、物品和文字展示实体拼装成的自定义模型，支持动画、玩家绑定和持久化。  
玩家只需客户端装载特定的资源包即可进入服务器，无需使用MOD。  

（Blockbench 扩展编辑模型）  

> [!IMPORTANT]
> 本插件仅为给Minecraft插件服务端添加可玩性/装饰性功能，不推荐使用此类插件做出内容不当的模型。
>
> 使用模型必须遵守[MINECRAFT EULA](https://www.minecraft.net/zh-hans/eula)；  
> 使用本插件时请勿滥用功能，您也必须要注意此插件容易意遇到版权问题；  
> 您应该清楚在不合时宜的场景给别人观看不雅/不当内容的模型是不正确的行为，且是对你有风险的（甚至是法律风险）；  
> 如果在搭载本插件的服务器游玩，除非服务器管理员严格把控模型，您应当知道可能会看到会让你感到反感合适，且无法在公众展示的糟糕内容；  
> 如果您看到了不喜欢的模型找我诉说的话，对不起我帮不到你，我很难去管理他们；  

> [!WARNING]
> 本项目大部分使用了AI生成  

> [!WARNING]
> 原版生存服务器能够承载的展示实体数量建议控制在为25000~30000之内，超出的话可能会导致掉刻！  
> 如果服务器性能有限请谨慎添加此插件！  

## 支持的服务端

**Paper** https://papermc.io/  
**Purpur** https://purpurmc.org/  
**Leaf** https://www.leafmc.one/
  
*（其他服务端未测试）*

## 效果展示
![玩家绑定模型](/image/img1.png "玩家绑定模型")  

## 模型范例

[模型库](https://github.com/theLIKImk/displaycustom-models).

当前插件 0.2.3 支持 JSON v1–v15。装备外观、动画组、隐藏标签和移动底座可在 Blockbench 中配置。[模型协议](docs/AI_MODEL_SPEC.md) · [显隐与移动测试](docs/examples/visibility-movement-test.md)

颜色包 v1.1 支持 16,777,216 种 RGB。模型可使用 `display_custom:colors/123abc`，其中六位十六进制可按需替换。旧色号和命名别名继续可用。[颜色资源包](https://github.com/theLIKImk/displaycustom/releases/tag/assets)

0.2 内置苦力怕娘动作菜单范例。客户端启用发布页的 `creeper_girl-resourcepack.zip` 后，可用 `/dc use creeper_girl` 绑定，再用 `/dc menu` 打开菜单。箱子菜单支持翻页，原生对话框由客户端滚动。[模型文件](src/main/resources/models/creeper_girl.json) · [0.2 下载](https://github.com/theLIKImk/displaycustom/releases/tag/v0.2)

## 权限节点

| 权限节点 | 用途 | 默认 |
|---|---|---|
| `displaycustom.admin` | 管理员权限，包含下列全部权限 | OP |
| `displaycustom.info` | 查看帮助、插件版本、项目信息、模型信息、实例列表和资源包说明 | 所有人 |
| `displaycustom.use` | 绑定或卸载自己的模型，切换自己的模型显示 | OP |
| `displaycustom.menu` | 打开自己的模型菜单，操作放置实例另需 `displaycustom.play` | 所有人 |
| `displaycustom.use.others` | 给其他玩家绑定模型，另需 `displaycustom.use` | OP |
| `displaycustom.spawn` | 生成持久化展示模型 | OP |
| `displaycustom.remove` | 移除模型实例 | OP |
| `displaycustom.play` | 播放放置模型的动画 | OP |
| `displaycustom.stop` | 停止放置模型的动画 | OP |
| `displaycustom.clear` | 清理所有放置模型及玩家绑定 | OP |
| `displaycustom.reload` | 重载模型、配置和语言文件 | OP |
| `displaycustom.debug` | 保留的调试权限节点。`/dc debug playerstatus` 实际检查 `displaycustom.admin` | 关闭 |

`/dc help` 按权限显示分类命令，`/dc version` 显示版本，`/dc about` 显示项目链接。两项调试开关会在重启后恢复。[开发记录](docs/DEV_HISTORY.md) · [披风和发束测试模型](docs/examples/bone_collision_demo.json)

## 自动构建

[GitHub Actions](https://github.com/theLIKImk/displaycustom/actions/workflows/build.yml) 会在推送到 `main` 或向 `main` 提交拉取请求时运行，也可通过 **Run workflow** 手动执行。构建成功后，在当次运行页面的 **Artifacts** 下载 `paper-plugin` 或 `blockbench-plugin`。

## 从源码构建

使用 JDK 25、Maven 3.9+、Node.js 22+ 和 Python 3。从 [GGUI 0.0.2](https://github.com/theLIKImk/displaycustom-ggui/releases/tag/v0.0.2) 下载 JAR，放在仓库根目录后运行以下命令。

```sh
npm ci --prefix scripts
node scripts/build-resource-pack.mjs
python scripts/build-color-pack.py --output src/main/resources/resourcepacks/display-custom-colors-1.1.zip
mvn -B -ntp install:install-file -Dfile=display-custom-ggui-0.0.2.jar -DgroupId=io.github.displaycustom -DartifactId=display-custom-ggui -Dversion=0.0.2 -Dpackaging=jar -DgeneratePom=true
mvn -B -ntp clean package
node scripts/test-blockbench-bridge.mjs
node scripts/build-blockbench-plugin.mjs
```

- 服务端插件生成在 `target/display-custom-0.2.3.jar`。需要本地 Maven 依赖时，将 `package` 换成 `install`。
- Blockbench 扩展生成在 `release/display_custom_bridge.js`，可在 Blockbench 的插件管理界面从文件加载。

## 安装

把 JAR 放入 Paper 的 `plugins/` 后启动。

## 文档

- [安装、命令与排错](docs/DEV_GUIDE.md)
- [模型 JSON 协议](docs/AI_MODEL_SPEC.md)
- [Paper 插件 API](docs/PLUGIN_API.md)
- [Blockbench 使用说明](docs/blockbench-bridge.md)
- [建模标签基准](docs/MODEL_TAGS.md)
- [技术文档](docs/TECHNICAL.md)
- [开发记录](docs/DEV_HISTORY.md)
- [移动底座测试](docs/examples/visibility-movement-test.md)
- [Blender 桥接历史说明](docs/blender-bridge.md)
