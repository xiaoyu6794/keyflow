# 设计

## 组件

| 组件 | 职责 |
|---|---|
| MapService | 无障碍服务：拦截按键、判断前台包名、连点、看门狗 |
| Injector | 手势注入：按键、松开、移动、多指状态 |
| OverlayService | 悬浮球、面板、定位准星、键位点、按键捕获 |
| MainActivity | 首页、悬浮窗、设置、WASD 自动识别 |
| EditActivity | 键位编辑、模式、方向、目标应用、微调 |
| DiagActivity | 诊断日志与触摸测试 |

## 按键捕获

无障碍配置需要：

- flagRequestFilterKeyEvents
- canRequestFilterKeyEvents
- canPerformGestures
- canRetrieveWindowContent
- flagRetrieveInteractiveWindows

onKeyEvent 里 DOWN 记录、UP 释放。repeatCount > 0 的重复事件只当心跳，绝不重复触发。
前台包名用 getRootInActiveWindow 取，失败再用 getWindows 和最近的 window 事件兜底。
包名不匹配就直接 return false 放行。

## 注入模型

系统限制：同一时间只允许一个 gesture；新 gesture 会取消旧的；单笔画 / 手势最长 60 秒；
一个 GestureDescription 最多 20 条 stroke；所有 stroke 同时开始。

### 按住

下发一条 1ms、willContinue=true 的 stroke。手势结束后指针不会抬起，因为
mIsEndOfPath 只在 willContinue=false 时成立。这根手指会一直保持按下。

### 松开

对同一根手指 continueStroke 一条 1ms、willContinue=false 的笔画。
续接要求路径起点等于上一段终点，所以用同一个点。
如果还有别的手指按着，就在同一个 gesture 里把它们也续接 1ms、willContinue=true。
这样松开一根手指不会取消其他手指。

### 移动（摇杆）

对全部按住的手指续接。摇杆那根用 moveTo + lineTo 从旧点滑到新点，时长约 45ms；
其余手指用零长度路径原地续接。手指不抬起，游戏只收到 ACTION_MOVE。

### 增加手指

续接手势不允许增加触点，只能下发一个全新的 gesture。这会先取消旧手势，
再按新集合重按。为了给游戏一帧时间处理取消，新 stroke 的 startTime 设为
「多键重建间隔」（默认 16ms）。

这是 Android 无障碍注入的硬限制，不是实现 bug。

## 方向键摇杆

每个方向键可以标记 dir = 上 / 下 / 左 / 右。所有方向共用一个 pointer：

- 单个方向：落在该方向的定位点。
- 两个垂直方向：落在两点的中点，形成 45 度斜向。
- 相反方向：抵消。
- 三个方向：按剩下的那个轴走。

换方向只移动同一根手指，所以 W + A、W + D 这类组合不会产生第二个触点。

## 坐标

定位准星是一个全屏 overlay，用 MotionEvent.getRawX / getRawY 取屏幕坐标，
保存成像素。注入时使用同一套屏幕坐标，不做比例换算。
全局校准偏移和单键微调叠加在保存点之上。

## 时序

| 场景 | 默认 |
|---|---|
| 点击按住 | 28ms |
| 连点间隔 | 90ms |
| 摇杆滑动 | 45ms |
| 多键重建间隔 | 16ms |
| 丢键看门狗 | 90s |

## 已知限制

- 增加一根新手指必然取消并重按所有手指。
- 连点与移动同时用会反复重建手势。
- 真实手指触屏可能取消注入手势。
- 换分辨率 / 横竖屏后坐标失效，需要重新定位。
