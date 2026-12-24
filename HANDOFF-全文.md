# 键流 KeyFlow · 完整交接文档
（生成于 2.4.4 / versionCode 184，用于新开对话接手）

## 0. 一句话现状
输入/注入层 = 已发布的 v2.4.3 代码，但加了 2026-12-09 的最新改动：
多指改长时长新笔画（不用 continueStroke）、外部取消后 200ms 死区、前台识别 800ms 缓存。
**vc179 是用户认可的手感基线**，之后每一项改动都要单独立项、单独出包对比。

## 1. 项目与交付
- 仓库：/root/proj/keyflow，GitHub https://github.com/xiaoyu6794/keyflow
- 纯 Java + View，**没有 XML layout、没有 Compose、没有 Gradle**。
- 构建：`./build.sh`（aapt2 + javac + d8 + tools/inject_dex.py + zipalign）
- 签名：`apksigner sign --ks /root/tools/kf.jks --ks-key-alias kf --ks-pass pass:kfpass123 --key-pass pass:kfpass123 --out build/keyflow.apk build/aligned.apk`
- 交付：复制到 `/sdcard/Download/DSH-Go/键流-vX.Y.Z.apk` + `键流-最新.apk`，用 present 工具给用户。
- 中文回复，简洁，代码 diff 风格。
- 所有 bash/文件操作都要 sandbox_permissions: "danger-full-access" 并写理由（本机没有可用沙箱后端）。

## 2. 版本号规则（用户定，必须执行）
1. 出包前先查 GitHub 最新 release：`gh release list --limit 1` 或 `gh api repos/xiaoyu6794/keyflow/releases/latest`
2. versionName = 已发布版本 +0.0.1（例：发布 2.4.3 → 本次 2.4.4）。**没发布就一直 2.4.4**。
3. 末位上限 6，超过进位：2.4.6 → 2.5.1；2.5.6 → 2.6.1。永不跳级。
4. versionCode 每个包 +1，绝不脱节。
5. 每次回复结尾写：**本次版本号 X / versionCode N · 基线 Y · 已上传 GitHub 的是 Z**
6. 计算脚本：tools/next_version.sh

## 3. 发布流程（用户说“发布”才做）
```
git tag -a vX.Y.Z -m "键流 vX.Y.Z"
git -c http.version=HTTP/1.1 push origin main vX.Y.Z
git archive --format=zip --prefix=keyflow-vX.Y.Z/ vX.Y.Z -o /tmp/keyflow-vX.Y.Z-source.zip
gh release create vX.Y.Z build/keyflow.apk /tmp/keyflow-vX.Y.Z-source.zip --title "键流 vX.Y.Z" --notes-file /tmp/notes.md
# assets 命名：keyflow-X.Y.Z.apk、keyflow-vX.Y.Z-source.zip
```
提交要用：`git -c user.name=keyflow -c user.email=keyflow@local commit`

## 4. 代码地图（src/com/dsh/keyflow/）
| 文件 | 职责 |
|---|---|
| MapService.java | 无障碍服务：onKeyEvent 收键、映射到触点、前台识别、摇杆/视野滑动逻辑 |
| Injector.java | 唯一的手势注入层：hold/apply/move/movePath/tap/release/rebase/resync/dispatch |
| OverlayService.java | 悬浮球 + 悬浮面板（分区：按键/鼠标/悬浮窗）+ 定键位/范围定位界面 |
| MainActivity / AppKeysActivity / EditActivity / SlideActivity | 应用列表、某应用的键位页、键位编辑页、滑动按键设置页 |
| Cfg.java | SharedPreferences 封装：items JSON、布局名、鼠标范围、键盘滑动范围等 |
| MapItem.java | 键位数据：id/kind/dir/mode/x,y/ox,oy/jitter/vspeed/vdist/viewMode/vinput |
| Ui.java / Ico.java / PressCard.java / Zoom.java | 控件工厂、图标、Q弹卡片、转场 |
| Diag.java | 日志（用户看的诊断页数据源） |

### 关键常量 / 约定
- 触点 id：JOY_ID=-1（==PIVOT_ID）、MOUSE_ID=-2、JOY_TOUCH_ID=-3、键位 id ≥ 1（Cfg.nextId = max+1）
- 鼠标左键的伪键码 = -101（Keys.M_LEFT），它只是 keyCode，**不是触点 id**（日志 `按着=[-101,51]` 是按键表）
- MapItem.kind：KIND_KEY=0、KIND_JOY=1、KIND_WHEEL=2、KIND_VIEW=3
- MapItem.mode：MODE_HOLD / MODE_TAP / MODE_REPEAT / MODE_DRAG
- 方向 dir：1上 2下 3左 4右
- 默认布局名：方案1（迁移标记 mig_layout_name），自动命名 方案2、方案3…

### 本机配置键（SharedPreferences）
mouse_range_pct / mouse_cx / mouse_cy（鼠标滑动范围）
view_range_pct / view_cx / view_cy（键盘滑动范围，本轮新加）
slide_speed（滑动按键灵敏度）、card_anim、anti_on（防干扰）等

## 5. 已确认的经验（血泪，别重犯）
1. **不要往输入层加节流/冷却/三振/补按/续接**——全试过，结果：按键无响应、幽灵手指、越改越乱。
   用户原话：“你看这版的移动时按技能键多丝滑，只是稍微有一点点停顿，你之前改的越改越乱，最后甚至不能同时按了。”
2. 加按时 v2.0 的“全部手指重新按下”手感好；但独立方向键（W+D）会瞬断 → 用 184 的长时长新笔画方案。
3. `getWindows()` 是跨进程 IPC，**绝不能放在注入/按键路径上**（会导致 dispatch 耗时 24ms 被系统 cancel）。
4. 多指手势不要用 `continueStroke`（部分 ROM 判非法手势直接 cancel）。
5. 系统 cancel 后立刻重发会死循环 → 200ms 死区是必要的。
6. dispatchGesture 是单通道：新手势会顶掉旧手势，旧手势 onCancelled（`旧代忽略`）属正常。
7. Adobe AIR 类游戏只认 UP 不认 CANCEL → 抬手要发真 UP。
8. 卡片（PressCard）必须 setOrientation(VERTICAL)，否则横排错乱。

## 6. 当前未完成 / 待做（按用户最后要求）
### A. 编辑视野滑动页删减（未做）
文件 EditActivity.java，删掉：
- 「平滑移动 / 间隔移动」两个按钮（viewMode 选择）
- 「视野中心」整块
- 「防干扰」开关（anti_on）
只保留：滑动模式切换、滑动速度、四个方向键选择、自动识别、目标应用、保存。
注意：删开关后 Cfg.antiOn() 引用要处理（保持默认 false 即可，别删函数）。

### B. 滑动按键配置改成“游戏内小窗”（未做）
用户原话：“点击滑动按键配置后会跳转到键流应用中，我想要的效果是像配置普通按键那样，屏幕变黑一点，左侧小窗区域出现和配置普通按键时一样的页面。”
- 现在 SlideActivity 是独立 Activity（会切出游戏）。
- 目标：做成 OverlayService 里的悬浮小窗（参考 startMouseRangePos / addKey 的“定键位”那套：屏幕变暗 + RangeView + 底部小条），背景变暗 0x66000000，左侧小窗卡片，四行 上/下/左/右 + 灵敏度滑杆。
- 按键捕获已经可用：MapService.capture = new MapService.KeyCapture(){ onCaptured(int code) }（项目已有），捕获会被吃掉不参与映射。
- 方向键落地方式：写/更新 dir=1..4 的 KIND_KEY 键位（MODE_HOLD），没有 KIND_VIEW 时补一个作为圆心。

### C. 键盘滑动“移动时不能像鼠标那样无冲突”（未解决）
现象：按住方向键滑动视野时，走动中会冲突；鼠标滑动模式在“其他手指按住”时是**不绕行、只在屏幕内滑**的（mouseFlush 里的 `!solo` 分支），键盘滑动应照抄这套策略。
参考实现：MapService.mouseFlush 里 solo/非 solo 两种处理 + `inj.rebase`。

### D. 待验证
- 184 的独立方向键（W+D 前进不再停）是否真的修好
- 184 的 200ms 死区是否让车“顿 200ms 后能跑”
- 前台识别缓存后是否还误判（日志 `[ForegroundResolve]` 应该只在切换时出现）

## 7. 排障日志关键字
```
[ForegroundResolve] 通过getWindows确认前台为: xxx（active）
[ForegroundResolve] 拦截系统弹窗 xxx
[ForegroundResolve] 拦截非 Activity 事件 xxx / android.widget.Toast
[独立方向键] dispatch strokes=2 ids=...
外部取消，进入 200ms 死区
手势被外部取消[tag] #N · 在按=...
旧代忽略
注入节流丢弃 / 注入间隔过密（早期版本才有，现已移除）
```

## 8. 用户设备 / 游戏
- 手机：2560×1163 横屏游戏画面（截图比例 1163×2560）
- 主测游戏：异环 com.hottagames.yh.laohu；另有火影忍者
- 蓝牙键盘 + 鼠标；安卓 13+，侧载需「允许受限制的设置」

## 9. 新对话开场建议
先读本文件 → 确认 git status → 问用户这次要改哪一项（A/B/C 或其它）→
**一次只改一处，单独出包**，出包后让用户验证手感再动下一步。
