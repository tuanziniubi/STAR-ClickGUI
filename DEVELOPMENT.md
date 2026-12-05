# 开发续接 · Star ClickGUI 1.5.0-local.1

本项目是 Minecraft Java 版的客户端模组，基线为 Minecraft 1.20.1、NeoForge 47.1.106、JDK 17、Gradle 8.8、ForgeGradle 6.0.29。模组 ID 沿用 `prismclickgui`；Git 标签 `v1.4.0` 是既有基线；1.4.1 续接单人搭路练习；1.4.2 将转头移到本地模型渲染。

## 构建、运行和打包

在项目目录打开 Windows PowerShell：

```powershell
# 构建并重新混淆发行 JAR
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-local.ps1 clean build
# 启动 Gradle 开发客户端，运行目录为项目下的 run/
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-local.ps1 runClient
# 打包模组源码
powershell -NoProfile -ExecutionPolicy Bypass -File .\package-source.ps1
```

发行 JAR 位于 `build/libs/star-clickgui-1.5.0-local.1.jar`。构建脚本会校验下载的 Gradle 压缩包的 SHA-256；依赖及开发客户端资源由 Gradle 获取。游戏内默认按右 Shift 打开菜单。旧实例的 `config/prismclickgui.json` 可沿用。

## 代码入口

| 工作项 | 入口 |
|---|---|
| 模组注册、版本、按键和事件 | [PrismMod.java](src/main/java/dev/prismclickgui/PrismMod.java)、[PrismClient.java](src/main/java/dev/prismclickgui/PrismClient.java) |
| 菜单、设置读写 | [ClickScreen.java](src/main/java/dev/prismclickgui/ClickScreen.java)、[PrismConfig.java](src/main/java/dev/prismclickgui/PrismConfig.java) |
| HUD、手动放块统计 | [HudRenderer.java](src/main/java/dev/prismclickgui/HudRenderer.java)、[Activity.java](src/main/java/dev/prismclickgui/Activity.java) |
| 单人搭路练习 | [PracticeScaffold.java](src/main/java/dev/prismclickgui/PracticeScaffold.java)；启用绑定当前世界与玩家，配置仅保存模式和速率 |
| 字体、背景模糊 | [PrismFont.java](src/main/java/dev/prismclickgui/PrismFont.java)、[Glass.java](src/main/java/dev/prismclickgui/Glass.java) |

模组源码采用 [MIT](LICENSE)；随包 Noto Sans SC 字体采用 [SIL OFL 1.1](src/main/resources/META-INF/noto-sans-sc-ofl.txt)。

## 回归状态

1.4.0 在隔离实例进入过单人世界，HUD 字重和阴影配置已确认写盘。多人头像与血条、箱床轮廓及手动放置后的方块余量变化仍待游戏内确认。

现有[离线放块夹具](bridge-anticheat-fixture.md)独立于模组，不进入发行 JAR。用 Python 3.10+ 执行 `python test_bridge_anticheat_fixture.py` 可验证夹具本身；这不代表已接入实际服务端检测器。

本地仓库仅跟踪源码、构建配置、许可证和独立测试。游戏存档、账号资料、启动参数、日志、截图、缓存及生成产物未纳入快照。
