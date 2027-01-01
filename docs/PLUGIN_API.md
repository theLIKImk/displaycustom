# 自定义展示实体 · Paper API 0.2

简体中文 | [English](PLUGIN_API.en.md)

其他 Paper 插件可以通过 Bukkit 的 `ServicesManager` 获取 `io.github.displaycustom.api.DisplayCustomService`。服务在 DisplayCustom 启用后注册，停用时注销。

## 接入

在调用方的 `plugin.yml` 中声明依赖，确保 API 由 DisplayCustom 的类加载器提供。

```yaml
depend: [DisplayCustom]
```

编译时将本项目安装到本地 Maven 仓库，并在调用方使用 `provided` 依赖。

```xml
<dependency>
  <groupId>io.github.displaycustom</groupId>
  <artifactId>display-custom</artifactId>
  <version>0.2.3</version>
  <scope>provided</scope>
</dependency>
```

## 生成和控制模型

```java
import io.github.displaycustom.api.DisplayCustomService;

var service = getServer().getServicesManager().load(DisplayCustomService.class);
if (service == null) {
    throw new IllegalStateException("DisplayCustom service is unavailable");
}

String id = service.spawn("pelican_bicycle", location);
service.play(id, "ride", 1.0);
// service.stop(id);
// service.remove(id);
```

- `modelIds()` 和 `animationNames(modelId)` 返回当前已加载定义的只读快照。
- `animationNames(modelId)` 包含动画组 ID。把组 ID 传给 `play` 或 `playBlock` 时，按模型配置从组内选播一段。
- 在 Paper 主线程调用 API。生成使用 `Location` 的坐标和水平朝向，并验证模型与生成位置。
- `spawn(modelId, location)` 生成临时实例，随区块卸载或服务端停止清理。第三个参数传入 `true` 可持久化实例。
- `play`、`stop` 和 `remove` 使用返回的实例 ID。移除也支持尚未恢复的持久化实例。
- 这些方法由服务端插件调用，权限检查由调用方负责。玩家执行 `/dc` 时仍应用原有权限节点。

## 玩家绑定与自定义方块

```java
service.bindPlayer(player, "creeper_girl");
var boundModel = service.playerModel(player);
// service.unbindPlayer(player);

var blockModels = service.blockModelIds();
var block = service.setBlock("block_example", location);
String instanceId = block.id();
service.playBlock(instanceId, "activate", 1);
var item = service.blockItem("block_example", 1, null);
```

`blockAt(location)` 按网格坐标查询，`block(instanceId)` 按唯一 ID 查询，`placedBlocks()` 包含未加载区块里的方块。方块 ID 在重启和区块卸载后保留。`removeBlock(instanceId)` 同时移除模型、存档和方块自己的屏障。

对已配置移动底座的方块，可调用 `moveBlock(instanceId, location)`。目标必须为同一世界的已加载空方格。移动后保留原实例 ID，使用传入朝向并保存新位置。

```java
@EventHandler
public void onCustomBlockUse(CustomBlockInteractEvent event) {
    if (event.getAction() == CustomBlockInteractEvent.Action.USE
            && event.getBlock().modelId().equals("block_example")) {
        service.playBlock(event.getBlock().id(), "activate", 1);
        event.setCancelled(true);
    }
}
```

从 `io.github.displaycustom.api` 导入 `CustomBlockInteractEvent`。事件在主线程触发，提供玩家、使用手和方块实例。取消 `USE` 会阻止模型配置的右键动画，取消 `START_MINING` 会阻止开始挖掘。挖掘完成还会发 Bukkit 的 `BlockBreakEvent`，物品放置会发 `BlockPlaceEvent`。
