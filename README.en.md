# KeyFlow

Android key mapping via the Accessibility API. **No root, no ADB.**

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

KeyFlow intercepts physical keys with an accessibility service and injects real touch events
through Android's gesture API. The core promise is simple: **hold means hold, release means release.**

## Features

- True press-and-hold using willContinue strokes.
- A floating ball to place hotspots inside any app, WYSIWYG.
- WASD-style direction keys share one pointer and synthesize diagonals.
- Tap / hold / repeat modes, per-app targeting, diagnostics screen.
- Phone and tablet layouts.

## Install

Download the APK from [Releases](https://github.com/xiaoyu6794/keyflow/releases).
Enable the accessibility service, overlay permission and notifications.

## Build

No Gradle required. See [docs/BUILD.md](docs/BUILD.md).

~~~bash
export ANDROID_JAR=$HOME/sdk/android-33.jar
export D8_JAR=$HOME/tools/r8.jar
./build.sh
~~~

## Design

The injection model is documented in [docs/DESIGN.md](docs/DESIGN.md).

## License

MIT.
