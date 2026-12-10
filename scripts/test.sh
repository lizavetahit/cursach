#!/usr/bin/env bash
# Збірка програми та запуск модульних тестів (Linux/macOS). Потрібен лише JDK 21.
set -e
export LC_ALL="${LC_ALL:-C.UTF-8}"   # кирилиця в іменах файлів на Linux
cd "$(dirname "$0")/.."
rm -rf out outtest
mkdir -p out outtest
if [ -n "$(find src/main/java -name '*.java' 2>/dev/null)" ]; then
  find src/main/java -name '*.java' > out/sources.txt
  javac -encoding UTF-8 -d out @out/sources.txt
fi
find src/test/java -name '*.java' > outtest/sources.txt
javac -encoding UTF-8 -cp "out:lib/*" -d outtest @outtest/sources.txt
java -Dfile.encoding=UTF-8 -cp "out:outtest:lib/*" ua.kpi.shell.RunTests outtest
