# 构建

键流不使用 Gradle。构建链是：

javac (JDK 17) → D8 → aapt2 compile / link → 注入 classes.dex → zipalign → apksigner

## 依赖

| 工具 | 用途 |
|---|---|
| JDK 17 | 编译 Java 8 字节码 |
| aapt2 | 编译和链接资源 |
| d8 或 r8.jar | 把 class 转成 dex |
| zipalign | 4 字节对齐 |
| apksigner | 签名 |
| android.jar | platform 33 的编译桩 |
| python3 | 注入 dex |

Debian / Ubuntu 可以装：

~~~bash
sudo apt install aapt2 apksigner zipalign openjdk-17-jdk python3
~~~

android.jar 可以从 Android SDK Platform 33 获取；r8.jar 可以从 build-tools 或 Maven 获取。
没有 d8 命令时，用 D8_JAR 指向 r8.jar。

## 环境变量

| 变量 | 默认 | 说明 |
|---|---|---|
| ANDROID_JAR | $HOME/sdk/android-33.jar | 编译用 android.jar |
| D8_JAR | $HOME/tools/r8.jar | 没有 d8 命令时使用 |
| KEYSTORE | 空 | 不设置则输出未签名 APK |
| KS_ALIAS | keyflow | 签名别名 |
| KS_PASS | 空 | keystore 密码 |
| KEY_PASS | 同 KS_PASS | key 密码 |
| OUT | build | 输出目录 |

## 构建

~~~bash
export ANDROID_JAR=$HOME/sdk/android-33.jar
export D8_JAR=$HOME/tools/r8.jar
./build.sh
~~~

产物：build/keyflow.apk（或 keyflow-unsigned.apk）。

## 签名

~~~bash
keytool -genkeypair -keystore keyflow.jks -alias keyflow \
  -keyalg RSA -keysize 2048 -validity 10000
export KEYSTORE=$PWD/keyflow.jks
export KS_ALIAS=keyflow
export KS_PASS=your-password
./build.sh
~~~

不要提交 keystore。正式发布后要保留它，否则无法覆盖安装更新。

## 安装

~~~bash
adb install -r build/keyflow.apk
~~~

## 常见问题

- aapt2 link 的资源包必须作为位置参数传入，不能写成 -R res.zip。
- 单条手势 / 笔画上限 60 秒，长按续接逻辑已经处理。
- 如果 D8 报找不到类，检查 find 出来的 class 列表是否包含内部类。
- targetSdk 33 下不需要为前台服务声明类型；升到 34 时要补 foregroundServiceType。
