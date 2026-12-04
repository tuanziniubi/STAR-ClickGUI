# Star ClickGUI 1.4.0

Minecraft **Java 1.20.1** · **NeoForge 47.1.106** · **Java 17**。仅需安装在客户端。

1. 将旧版 Prism 的 JAR 移出实例的 mods 目录，再放入 Star ClickGUI 1.4.0。保留原配置即可迁移。
2. 右 Shift 打开或关闭；主菜单和暂停菜单也可用 Star ClickGUI 按钮打开。
3. 功能按行显示。左键切换，右键展开该项设置，再次右键收起。淡色 / 暗色、独立界面字重与 HUD 字重、整体字号、开场动画、界面模糊及打开热键都在「全局设置」。
4. 每项 HUD 独立设置文字颜色、底色、两种不透明度、缩放、字号和背景模糊。直接点击色卡即可。功能列表可开启动态彩虹并设速度；彩虹只覆盖文字与右侧色条，不改底色。右侧提供实时预览。
5. 设置保留在原实例的 config/prismclickgui.json，热键由 Minecraft options.txt 保存。模组 ID 保留 prismclickgui，不能与旧 JAR 同时加载。

## 渲染与功能

- ClickGUI、HUD 和通知共用随包的 Noto Sans SC。四档字重按屏幕像素生成独立抗锯齿字形，不依赖默认字体或资源包。
- 菜单保留半分辨率高斯背景；HUD 使用宽、高各四分之一的高斯缓冲，仅背景降采样，前景保持原生分辨率。「全局设置」中的 HUD 阴影支持 0–100% 调节。功能列表按本地化名称字符数降序，文字贴右。
- CPS 是过去 1 秒内游戏左键计数；BPS 是客户端观测的手动放块计数；移速以水平格/秒显示。手动放块浮窗显示快捷栏、主背包与副手内方块物品的总数，进度条以本轮已观察到的峰值为满格；最后一次放块 1.2 秒后收起。
- 玩家名片在多人世界中显示正被瞄准、未被遮挡的玩家、皮肤面部和同步血量。名片用动画进度条显示当前血量占最大血量的比例。箱子、床和玻璃轮廓只作用于准星直接命中的可见方块。

## 构建

在 Windows PowerShell 进入项目目录，运行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-local.ps1 build
```

产物位于 build/libs/。首次构建会下载 Gradle 8.8、ForgeGradle 与 NeoForge 依赖。使用 package-source.ps1 打包源码。

本地续接、源码入口和回归状态见 [开发续接说明](DEVELOPMENT.md)。
