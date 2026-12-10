#!/bin/sh
# Збірка Shell.jar (Linux/macOS) за допомогою JDK 21.
set -e
cd "$(dirname "$0")/.."
rm -rf out && mkdir -p out dist
javac -encoding UTF-8 -d out $(find src/main/java -name '*.java')
jar --create --file dist/Shell.jar --main-class ua.kpi.shell.Launcher -C out .
echo "Готово: dist/Shell.jar"
