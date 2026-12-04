# 自动搭路检测：服务端离线回归夹具

在 Star 工程目录运行，使用 Python 3.10+，无需安装依赖：

```powershell
python .\bridge_anticheat_fixture.py generate .\bridge-cases.ndjson
python .\bridge_anticheat_fixture.py expected .\bridge-expected.ndjson
python .\bridge_anticheat_fixture.py check .\bridge-actual.ndjson
```

1. `generate` 生成三条用例，每行一个 JSON 对象。生成的用例不含预期标签，服务端可单独读取。`expected` 可选，写出预期判定供人工核对。两个命令都使用新文件，避免覆盖已有文件。
2. 在服务端插件的测试代码中读取用例。每条用例创建独立的检测状态，按 `events` 顺序把样本交给**现有放块检测逻辑**。`step` 是离线样本序号，允许跳号，不是毫秒。每条样本带测试玩家坐标 `actor_position` 和放块目标坐标 `block_position`。这是检测器输入的抽象表示，不是 Minecraft 网络包；插件需要把它映射到自己的测试接口。仅记录判定，不触发封禁或世界写入。
3. 把检测器每个用例的最终结果写到 `bridge-actual.ndjson`，每行形如 `{"case":"manual_line","decision":"allow"}`。若该用例触发目标检测，则使用 `flag`。把结果交给 `check`；退出码 0 为全部匹配，1 为缺失、未知用例或判定不符，2 为格式或文件错误。

| 用例 | 输入 | 预期 |
|---|---|---|
| `manual_line` | 正常连续顺序放块 | `allow` |
| `manual_pause` | 中途停顿的正常放块 | `allow` |
| `detached_line` | 合成异常：放置位置与记录的玩家位置明显分离 | `flag` |

`detached_line` 检查检测器能否识别明显异常的放置样本；它不能证明检测器识别了其他自动搭路行为。夹具只读写本地文件、扫描检测结果，既不启动 Star 客户端，也不连接游戏服务器。实际插件判定须由插件的测试代码输出；直接用预期文件检查，只能验证报告对比器。
