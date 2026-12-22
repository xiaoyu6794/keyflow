# 键流 KeyFlow 交接文档

> 生成时间：2026-12-20（Asia/Shanghai）
> 当前版本：2.5.3 / versionCode 208（本地构建，替换 2.5.3）
> 代码：/root/proj/keyflow（纯 Java + View，无 Gradle/Kotlin/Compose）
> 远端：https://github.com/xiaoyu6794/keyflow

## 1. 一句话现状

键流已可用：键盘/鼠标/手柄映射到屏幕触摸、摇杆+攻击并发、视角拖拽、连点、拖动、连发、主题色、图标。
近期主要在处理 dispatchGesture 单通道的取消风暴 / 触点 id 冲突 / 鼠标视角范围与抽搐，已收敛；第 7 节记录了本轮的定论（越界策略、注入与真实触摸互斥）。

## 2. 构建与签名（每步都要 sandbox_permissions=danger-full-access）

    export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64
    export PATH="$JAVA_HOME/bin:$PATH"     # apksigner 需要 java 在 PATH
    cd /root/proj/keyflow
    ./build.sh                              # 产出 build/keyflow-unsigned.apk 与 build/aligned.apk
    apksigner sign --ks /root/tools/kf.jks --ks-key-alias kf \
      --ks-pass pass:kfpass123 --key-pass pass:kfpass123 \
      --out build/keyflow.apk build/aligned.apk
    apksigner verify build/keyflow.apk
    aapt2 dump badging build/keyflow.apk | head -1
    cp build/keyflow.apk "/sdcard/Download/DSH-Go/键流-v2.4.4.apk"
    cp build/keyflow.apk "/sdcard/Download/DSH-Go/键流-最新.apk"

- 改版本：只改 AndroidManifest.xml 的 android:versionCode（每次出包必须 +1，否则提示“已安装相同应用”）。versionName 由用户指定（当前 2.4.5）。
- Shizuku 依赖：`libs/shizuku-{api,provider,shared}-13.1.5.jar`，`build.sh` 会把它们加进 javac classpath 与 d8；Manifest 里已声明 `ShizukuProvider`（authority `com.dsh.keyflow.shizuku`）和 `moe.shizuku.manager.permission.API_V23`。
- 提交：git -c user.name=keyflow -c user.email=keyflow@local commit -q -m "..."（本机没配全局 git 身份）。
- 推送常因网络失败（GnuTLS -110 / 连接超时）：用 git -c http.version=HTTP/1.1 push 并重试；gh（API）通常可用。

## 3. 发布状态

- 已发布 Release：v1.1~v1.5、v2.0、v2.1、v2.2、v2.3、v2.4（tag 2ff6f46）、v2.4.2（tag e19dd40，versionCode 100）、v2.4.3（versionCode 159，2026-12-08）、v2.4.4（versionCode 188，2026-12-19）、v2.4.5（versionCode 194，2026-12-20 替换包）、v2.4.6（versionCode 195，2026-12-20，悬浮窗/重启前台识别修复）、v2.4.7（versionCode 196，2026-12-20，前台识别窗口焦点优先）。
- 上一本地包：v2.4.8（versionCode 197，2026-12-20，设置重排 / 蓝牙设备 / 批量修改键位 / 摇杆编辑）。
- 当前本地包：v2.4.9（versionCode 198，2026-12-20，批量键位操作条 / 删除重映 / 面板精简 / 应用页摇杆）。
- 当前本地包：v2.5.3（versionCode 208，2026-12-22，键位码卡片 / 导入方案名自动 / 弹窗限高 / 卡片选项缩放 / 坐标修复）。
- versionCode 101~191 只在本地，未单独发布；2.5.2 已发布到 GitHub（versionCode 205），下一版建议 2.5.4 / versionCode 209。
- 发布流程：git tag -a vX.Y.Z -m "键流 vX.Y.Z" → git -c http.version=HTTP/1.1 push origin main 与 tag → git archive 出源码包 → gh release create vX.Y.Z dist/keyflow-X.Y.Z.apk dist/keyflow-vX.Y.Z-source.zip --title "键流 vX.Y.Z" --notes-file。
- Release 附件命名：keyflow-X.Y.Z.apk、keyflow-vX.Y.Z-source.zip（git archive --format=zip --prefix=keyflow-vX.Y.Z/ vX.Y.Z）。

## 4. 代码地图

- MapService.java：无障碍服务：按键拦截、方向合并 applyDirs、摇杆/视野、组合键、连点、鼠标视角、守卫、看门狗
- Injector.java：所有 dispatchGesture 注入：hold/move/holdPath/release/releaseAt/releaseAll/tap/swipe/apply，代际 seq、strokesValid、gestureDone、held/lastDesired、resync、keepAlive
- ShizukuTouchInjector.java：Shizuku 输入注入后端（shell 身份 IInputManager.injectInputEvent，原生 MotionEvent 多指）；TouchInjector.java 为无障碍/Shizuku 两种注入的统一接口，MapService 按激活方式切换
- 注意：Shizuku 注入模式仍需要无障碍服务保持开启（只负责拦截物理按键和读前台窗口），触摸注入不再走无障碍 dispatchGesture。
- OverlayService.java：悬浮球/面板/二级弹层、录制键位、定位准星、鼠标接管、布局菜单
- EditActivity.java：键位编辑页、KeyDialog（录键弹层：触发方式 + 模式 + 长按毫秒滑杆）
- AppKeysActivity.java：某应用下的键位方案列表
- MainActivity.java：主页、底部导航 NavBar、设置页、外观、诊断入口
- Cfg.java：SharedPreferences 封装 + 默认值（trigHoldMs、mouseRangePct、holdStyle、rebuildMs）
- MapItem.java：键位模型 + JSON 持久化（key/ck/cb/jt/th/mr/...）
- Ui.java：主题色、圆角、卡片、滑杆、开关等控件工厂
- Diag.java：内存环形日志（240 条），诊断页直接读
- ShizukuActivation.java：Shizuku 激活封装（检测安装/运行/授权，反射调用 Shizuku.newProcess 执行 settings 命令自动开启无障碍服务）

## 5. 注入通道的关键约定（改之前务必看）

### 5.1 触点 id 分配（绝不能重复）

- -1  JOY_ID（等于 Injector.PIVOT_ID）：摇杆 / 视野拖拽（同一根手指，互斥使用）
- -2  MOUSE_ID：鼠标视角
- -3  JOY_TOUCH_ID：触摸摇杆
- >=1000：键位手指（MapItem.id）

历史事故：批量替换曾把 applyDirs/applyView 的 JOY_ID 换成 MOUSE_ID，导致摇杆和鼠标共用一个触点，表现为“移动键被拉回/视角不灵”。改 id 一定要 grep MOUSE_ID / JOY_ID / JOY_TOUCH_ID 全量核对。

### 5.2 dispatchGesture 语义

- 一次 dispatchGesture = 一条手势，包含当时所有手指；新的 dispatch 会取消正在跑的那条（onCancelled）。
- continueStroke 只能在“上一条手势已结束(onCompleted)”且笔画未被取消时使用；一条 StrokeDescription 只能续一次。
- 因此只要摇杆按住，任何新注入的手势必然包含 2 根以上手指——双指缩放是这条通道的物理下限，无法根治（用户已接受；缓解：摇杆键位贴屏幕左缘、鼠标移动范围）。

### 5.3 Injector 状态机

- held：最后一次成功注入的坐标；lastDesired：最后一次想要的坐标（move/holdPath 入口逻辑更新，不等注入结果）。
- strokesValid：held 里的笔画是否还能续接。只有“当前代”被取消才置 false（旧代取消不影响），dispatch 成功置 true。
- gestureDone：上一条手势是否结束；onCompleted/onCancelled 都做代际判断（my != seq 的旧代只打日志不动状态）。
- 孤儿手指 = held 有、lastDesired 无：apply() 与 holdPath() 都跳过并打“补释放孤儿手指”；release/releaseAt 入口就清 lastDesired。
- resync：80ms 冷却、连续 5 次暂停 500ms、暂停期间忽略取消、用 lastDesired 重建、只统计成功的。
- keepAlive：4 秒无注入就原地续接所有 held（坐标不变）；!gestureDone 时 500ms 重试。
- 模式切换（摇杆/视野）：先 release(JOY_ID)，60ms 后 modeReapply 再按（单 Runnable + removeCallbacks 去重）。
- **抬手窗口 endGrace**：release / releaseAt / releaseAll 发出后 45ms 内，鼠标注入要让路（MapService.mouseFlush 里查 inj.ending()）。
  否则「回中松开」那条手势会被鼠标的下一拍取消，游戏收不到抬手 → 摇杆锁死、角色一直往一个方向走。

### 5.4 鼠标视角

- mousePan 累积位移，16ms 一次 mouseFlush（60Hz）。
- 空闲判定用 lastMouseEventAt（≥250ms 才松），mouseFlushPending 标志防抢跑，松开失败重试 2 次。
- 鼠标移动范围：Cfg.mouseRangePct（0=关，10~45%），超出圆形则 tx=2cx-tx; ty=2cy-ty 绕到对面续接，日志“视角越界，绕到对面 x,y”。
- 中心用的是当前视野键位/屏幕中心，目前没有“点地图定位圆心”。

## 6. 已经踩过并修好的坑（别回退）

1. 前台识别把键流自己的 overlay 当“当前应用” → 窗口层判断 + TYPE_APPLICATION 过滤。
2. onAccessibilityEvent 里 p.toString() 空指针 → 已判空。
3. 连续配置不续录 → 复位标志位置错误（放在构建期而非点击回调）。
4. 批量替换删掉整个 onKeyEvent()（编译能过、按键全废）→ 已恢复。批量改代码务必核方法清单。
5. resync 死循环风暴（20ms 内 100+ 次）→ 死笔画不续接 + 冷却 + 上限 + 暂停。
6. 摇杆与鼠标共用 -2、触摸摇杆与鼠标共用 -2 → 已分隔为 -1/-2/-3。
7. 守卫里 if (id == MOUSE_ID) 被误改成 JOY_ID → 守卫把视角手指当残留释放。
8. 旧代 onCompleted/onCancelled 改状态 → 现在只打日志。
9. mouseHeld 先置 false 导致重试进不来 → 释放成功后才置 false。
10. 视图容器 clipChildren 裁掉放大的导航滑块 → 已关闭裁剪。

## 7. 待办 / 已完成

### A. 悬浮面板行顺序调整（已完成，v152）

顺序：新增键位、显示键位点、滑动模式、接管鼠标、鼠标移动范围。

### B. 设置 → 外观 → “卡片动画”（已完成，v151）

- Cfg.cardAnim：0=无、1=Q弹（默认 1）；设置页「外观」里有 无 / Q弹 两个 chip。
- 实现：Ui.card() 返回 PressCard（LinearLayout 子类），缩放挂在 dispatchTouchEvent 上，
  所以合并卡片点任一整行缩整张、应用列表里每张卡各缩各的；按下 0.96 / 松手 Overshoot(2.8) 回弹。
- **坑（已踩）**：PressCard 必须 setOrientation(VERTICAL)，否则整张卡横排、内容被挤到屏幕外，
  表现为卡片被撑得很高、只显示第一行。

### C. 鼠标视角范围（已完成，v153）

- 面板点「鼠标移动范围」→ 和定位键位一样的全屏定位：拖动选圆心、底部滑杆调半径、✕/✓。
- 圆心存 Cfg.mouseCx/mouseCy，MapService.mouseFlush 优先用它；半径仍存 mouse_range_pct（0~45%，屏幕短边百分比）。
- 圆内压到键位时圆环变红 + 提示文字变红。
- **越界策略分两种（都试过才定下来的）**：
  - 只有鼠标一根手指：走圆形范围，越界 rebase 到对面圆边（不拖过去 → 不抽搐）。
  - 有别的键按着（移动/摇杆）：**完全不绕行**，只把手指限制在屏幕内继续续接。
    绕行两条路都踩过坑：move 续接 → 一帧大位移抽搐；rebase 新按下 → 游戏判双指缩放、视角不转。
    停手 250ms 会自动松开，下次按下又从圆心开始。
- **真实触摸与注入互斥**：我们一 dispatch，系统会把用户正在做的手势取消；
  外部取消（my == seq）后延后 700ms 再重同步，给用户的真手让路，否则「左手按着键、右手滑不动」。
- **越界绕行**：必须「在对面圆边上重新按下」（Injector.rebase），不能 move 过去（那一帧就是一次大转角）；
  落点用 0.92×半径 保证还在圆内——早先用中心对称 2cx-x，落点距离不变仍在圆外，会每帧都绕、手指满屏乱跳。

## 8. 已知限制（不用再修）

- 双指同时按会触发部分游戏缩放（无障碍通道物理下限）。
- 视角“不灵敏”已改善（16ms + 范围 + idle 250ms）；再快只能改位移系数，会更肉，不建议。
- 长按触发（trigHold）与“按住”模式已解耦；默认“短按 + 按住”。

## 9. 日志速查（设置 → 更多 → 诊断 → 日志）

    keyDown 左 gen=12 键=29          方向按下（真实键码）
    keyUp 左 gen=13 键=29            方向抬起（也带键码）
    方向 dx=1 dy=0 上下左右=... gen=N  方向状态变化
    move 目标 431,722 lastDesired 547,722->431,722 (逻辑更新)
    dispatch[转向 -2 s0 摇杆(431,722)不动 s1 移动(1398,565->1402,570)] strokes=2 OK 耗时=1ms 间隔=16ms #57
    完成[加按 2 指] 用时=12ms #58     当前代完成
    完成[滑动 -1] #57 旧代(不改状态)   旧代完成，不改状态
    手势被取消[松开] #58 强制重建 · 在按=-1@431,722;-2@1398,565
    手势被取消[转向] #57 旧代忽略 · 当前在按=...
    补释放孤儿手指 -1（held 有、lastDesired 无）
    保留新手指 12（held 无、desired 有）
    重同步风暴，暂停 500ms（已连 6 次）
    视角静止 26Xms，松开 -2
    视角越界，绕到对面 x,y
    模式切换 0->1，先松开触点
    dispatch[心跳续接 1 指 431,722 距上次4018ms] strokes=1 OK

## 10. 交付约定（用户习惯）

- 每次改完必须给可安装 APK：/sdcard/Download/DSH-Go/键流-v2.4.2.apk + 键流-最新.apk，并在回复里用 present 附上。
- 回复末尾给「发布 / 先不发布」两个选项（除非用户明确要求直接发布）。
- 用户偏好：直接改代码 + 贴关键 diff，不要长篇解释；日志证据优先。
- **版本号规则（2026-12-08 最终版，自动执行，不用问）**：
  1. **每次给安装包之前，先去 GitHub 查已发布的最新版本**（gh release list --limit 1 / gh api .../releases/latest），
     versionName = 该版本末尾 +1（例：已发布 2.4.3 → 本次出包 2.4.4）。不按本地历史累加。
  2. **末尾上限是 6，超过就进位到前一位并回到 1**：2.4.6 → 2.5.1、2.5.6 → 2.6.1、2.6.6 → 2.7.1。
     算之前先跑 tools/next_version.sh <已发布版本>，例如 `./tools/next_version.sh 2.4.6` 输出 2.5.1。
  3. 用户让把某个版本发到 GitHub 后，它自动成为新基线（因为它就是"已发布的最新版本"）。
  5. 每次出包在回复里写清：本次版本号 / 基线 / 已上传 GitHub 的版本。
  6. versionCode 与 versionName 同步递增，绝不可脱节（versionCode 每个包 +1）。
  APK 文件名跟着 versionName 走（键流-vX.Y.Z.apk）。
- **用户偏好（2026-12-08 明确要求）**：以后新加的悬浮窗内设置条一律做小——宽度约屏幕的 1/5、贴屏幕底部正中，别占满整条。参考 startMouseRangePos 里的 barW。
- 用户环境：无沙箱后端，所有 bash/文件操作都要 sandbox_permissions=danger-full-access 并写一句理由。

## 11. 最近提交（由新到旧）

    993a02e feat: 鼠标移动范围（圆形越界绕对面）；视角频率 16ms；去掉鼠标数据
    c0d94ee fix: 关闭导航容器裁剪，滑块放大不被切边
    38bdd41 style: 滑块按压更大更慢，导航栏缩放更缓
    46273ce style: 导航滑块按压放大到 1.24
    fab1c4d feat: 文案改按键功能；导航栏按压回弹；视角范围 0.45
    086e18a fix: onCompleted 也做代际判断，旧代不改状态
    4d0a049 fix: 旧代取消不再把当前笔画标记失效
    fb84d6d fix: move 同坐标但笔画失效时也重按
    e7d4322 fix: 升级时一并复位 mouseHeld
    09343f7 fix: mouseHeld 延后置 false 使重试有效；移动时清重试计数
    c6a749d fix: 升级时清视角标志；idle 松开失败重试一次
    35dc5d5 fix: 视角空闲用标志位+补排，去掉 API29 hasCallbacks

## 手感基线（2026-12-08，用户确认）

- **versionCode 179 / 2.4.4 是手感基线**：移动中按技能「丝滑，只差一点点停顿」，用户认可。
- 输入层构成：
  - MapService.java / Injector.java = **已发布 v2.4.3** 的实现（git checkout v2.4.3 -- 恢复）
  - 唯一偏离：hold() 和 apply() 回到 **v2.0** 写法
    （加按 = 所有手指全部重新起笔画，无续接 / 无孤儿判断 / 无坐标替换）
- 遗留的微小停顿来自 dispatchGesture 替换手势本身：新手势接管时游戏会看到一次
  触点重建（约 1 帧），不是软件里的延时逻辑。
- **警告：不要再往输入层加节流 / 冷却 / 三振 / 补按 / 续接优化**，这些都试过，
  越加越糟（出现过按键无响应、幽灵手指）。要动只动一处、单独出包对比。
