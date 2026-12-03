# 键流 KeyFlow

Android 无障碍按键映射：把键盘按键变成屏幕上的真实触摸。**无需 Root，无需 ADB。**

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg)]()
[![Version](https://img.shields.io/badge/version-1.6-orange.svg)]()

<img src="docs/icon.png" width="96" align="right" alt="KeyFlow icon">

键流是给不支持键鼠的 Android 游戏加按键的小工具：无障碍服务拦截物理按键，系统手势注入真实触摸。
核心目标只有一个：**按住就是按住，松开就是松开**。

English overview: [README.en.md](README.en.md)

## v1.6 修复

- 按键不灵敏：默认重建间隔回到 16ms；加按后的摇杆补偿延迟 50ms；中心第一次滑出缩短到 30ms；松开后 200ms 内再按方向直接到位。
- 斜向距离：两个方向键的斜向改为两条方向线的交点，x/y 与四个方向键同距，不再缩到 70%。

## v1.5 新增

- **中心轮盘**：先定圆心，第一次按键从圆心滑出；两个键取夹角，松开先按的键回到后按的键。
- 入口：悬浮球面板「中心轮盘」、应用详情页「中心轮盘」、首页「◎ 中心轮盘」。
- 轮盘页可自动识别 W/A/S/D 的上下左右。

## v1.4 新增

- **方向键平滑转向**：W/A/S/D 换方向时，注入点沿圆环走弧线，不再从四个点直跳；斜向改为满半径。
- **移动中按技能**：重建后给摇杆补一个 4px 的 MOVE，角色不会一直停住；重建间隔默认 8ms。
- **首页按应用分组**：先看已经设置过键位的应用，点进去才看到这个应用的全部键位。
- 悬浮球面板只显示当前应用的键位。
- 移除独立滑动摇杆手柄，全部回到键盘。

## 特性

- **真实按住**：按下时下发 willContinue 笔画，手指一直按在屏幕上；松开时续接 1ms 收尾，干净抬起。
- **悬浮定位**：在其他应用/游戏里点悬浮球，拖动准星直接取点，所见即所得，不做比例换算。
- **方向键摇杆**：W/A/S/D 共用一个触点；换方向沿圆环平滑走弧线，斜向满半径。
- **三种模式**：点击 / 按住 / 连点。
- **应用限定**：只在指定包名里生效，其他应用直接放行。
- **诊断页**：按键码、前台应用、按住的手指、注入结果、触摸测试。
- **手机 / 平板**：横竖屏、宽屏自适应。

## 安装

1. 到 [Releases](https://github.com/xiaoyu6794/keyflow/releases) 下载最新的 APK。
2. 安装后打开键流，依次开启：**无障碍服务 → 悬浮窗 → 通知**。
3. Android 13+ 如果提示「受限制的设置」：应用信息 → 右上角 ⋮ → 允许受限制的设置，再回无障碍里打开。

## 快速上手

1. 首页 → 添加键位 → 按下 W。
2. 选「按住」，目标应用选游戏（不选 = 全部应用）。
3. 点「去定位」，游戏打开后拖动准星到摇杆的上方，保存。
4. 重复添加 A/S/D，然后在 设置 → 摇杆方向 → 自动识别已有的 WASD / 方向键。
5. 进游戏按住 W，再按 A，摇杆会沿圆弧滑到左上斜向；此时按 J 也能同时生效。

## 工作原理

Android 的无障碍手势有几个硬限制：同一时间只允许一个 gesture；单条笔画最长 60 秒；新 gesture 会取消旧的。

键流的做法：

- **按住**：下发一条 1ms、标记 willContinue 的笔画。手势结束后手指不会抬起，而是一直按住。
- **松开**：对同一根手指 continueStroke 一条 1ms、willContinue=false 的收尾笔画，手指在 1ms 后抬起。
- **移动**（方向键）：对所有按住的手指续接；摇杆那根沿圆环插值出一串点，45°/90° 转向都是弧线，斜向满半径。换方向不会取消其他手指。
- **加按新键**：系统不允许续接时增加触点，只能取消后重建所有手指；用「多键重建间隔」给游戏一帧时间处理取消。

## 中心轮盘（v1.5）

1. 设置圆心：把准星拖到游戏轮盘的中心。
2. 设置四个方向：W/A/S/D 在键位编辑里设为 上/下/左/右；轮盘页有「自动识别 W/A/S/D」。
3. 进游戏按方向键：
   - 第一次按键：触点从圆心滑到按键位置。
   - 再按第二个键：走两个按键的夹角（斜向）。
   - 松开先按的键：回到后按的键方向。
   - 全部松开后，下一轮的第一次按键又会从圆心滑出。

## 按应用管理

首页按应用分组，只显示已经设置过键位的应用；点一个应用，进去才看到这个应用的全部键位。

- 底部「＋ 选择应用添加键位」：先选应用，再进详情页添加。
- 「全部应用」组：不限定包名的键位。
- 悬浮球面板也只显示当前应用的键位。

更细的设计和踩坑记录见 [docs/DESIGN.md](docs/DESIGN.md)。

## 构建

不依赖 Gradle。需要 JDK 17、aapt2、d8/r8、zipalign、apksigner 和 android.jar（platform 33）。

~~~bash
export ANDROID_JAR=$HOME/sdk/android-33.jar
export D8_JAR=$HOME/tools/r8.jar
./build.sh
~~~

签名：

~~~bash
export KEYSTORE=$HOME/.android/keyflow.jks
export KS_ALIAS=keyflow
export KS_PASS=your-password
./build.sh
~~~

详见 [docs/BUILD.md](docs/BUILD.md)。

## 已知限制

- 增加一根新手指仍然要先取消再重按（Android 限制）；已补 4px MOVE，默认间隔 8ms，可在设置里调。
- 连点 + 按住移动同时用，每次连点都会重建手势，可能抖。
- 无障碍服务必须手动开启；部分 ROM 会限制侧载应用的无障碍权限。
- 换设备 / 改分辨率 / 横竖屏切换后需要重新定位。

## 目录

| 路径 | 说明 |
|---|---|
| src/ | Java 源码（无第三方依赖） |
| res/ | 图标、无障碍配置、字符串 |
| tools/inject_dex.py | 把 classes.dex 注入 APK |
| docs/ | 构建、设计文档 |
| build.sh | 一键构建 |

## 相关文档

- [docs/BUILD.md](docs/BUILD.md) — 不依赖 Gradle 的构建链
- [docs/DESIGN.md](docs/DESIGN.md) — 手势注入与摇杆设计
- [CHANGELOG.md](CHANGELOG.md)

## License

MIT，见 [LICENSE](LICENSE)。
