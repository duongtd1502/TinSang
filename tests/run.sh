#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
S=app/src/main/java/vn/vibecity/tinsang; O=$(mktemp -d)
# Android có sẵn org.json, máy tính thì không; chỉ dùng cho bài kiểm tra, không đóng vào app
if [ -z "${JSON_CP:-}" ]; then JSON_CP="$O/json.jar"; curl -fsSL --retry 3 -o "$JSON_CP" https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar; fi
javac -nowarn -encoding UTF-8 -cp "$JSON_CP" -d "$O" $S/{Net,Trace,Http,Text,News,Ai,Slots,Maker}.java tests/CoreTest.java
java -Dstdout.encoding=UTF-8 -cp "$O:$JSON_CP" vn.vibecity.tinsang.CoreTest
node --check app/src/main/assets/app.js
