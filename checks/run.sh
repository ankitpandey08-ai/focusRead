#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p build/checks
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d build/checks app/src/main/java/dev/focusread/app/WordStream.java app/src/test/java/dev/focusread/app/StreamChecks.java
java -cp build/checks dev.focusread.app.StreamChecks
