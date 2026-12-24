#!/usr/bin/env sh
# 算下一个版本号：末尾（patch）上限 6，超过就进位到前一位置 1。
# 用法：./tools/next_version.sh 2.4.3   → 2.4.4
#       ./tools/next_version.sh 2.4.6   → 2.5.1
#       ./tools/next_version.sh 2.5.6   → 2.6.1
v="$1"
[ -z "$v" ] && { echo "usage: $0 X.Y.Z" >&2; exit 1; }
major=$(echo "$v" | cut -d. -f1)
minor=$(echo "$v" | cut -d. -f2)
patch=$(echo "$v" | cut -d. -f3)
[ -z "$patch" ] && patch=0
[ -z "$minor" ] && minor=0
patch=$((patch + 1))
if [ "$patch" -gt 6 ]; then
  minor=$((minor + 1))
  patch=1
fi
echo "${major}.${minor}.${patch}"
