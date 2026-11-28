#!/usr/bin/env bash
set -euo pipefail

repo=$(dirname "$(dirname "$(realpath "${BASH_SOURCE[0]}")")")
output=$(realpath -m "${1:?Usage: tests/run-notes.sh NEW_OUTPUT_DIRECTORY}")
mkdir -p "$(dirname "$output")"
mkdir "$output"
compiler_dir=$(mktemp -d)
trap 'rm -rf -- "$compiler_dir"' EXIT

# Pin the Kotlin/JVM compiler independently of the runner image.
curl --fail --silent --show-error --location --retry 2 --max-time 600 --retry-max-time 600 \
  https://github.com/JetBrains/kotlin/releases/download/v2.4.21/kotlin-compiler-2.4.21.zip \
  --output "$compiler_dir/compiler.zip"
printf '%s  %s\n' 7cc140e76daf416a0424a5557f99afd7ca89ebd463ea1101261e3e01c33e75cd \
  "$compiler_dir/compiler.zip" | sha256sum --check
unzip -q "$compiler_dir/compiler.zip" -d "$compiler_dir"
"$compiler_dir/kotlinc/bin/kotlinc" -version > "$output/kotlin-version.log" 2>&1
"$compiler_dir/kotlinc/bin/kotlinc" "$repo/tests/Notes.kt" -jvm-target 17 -Werror \
  -include-runtime -d "$output/check.jar" 2>&1 | tee "$output/compile.log"
java -jar "$output/check.jar" "$repo" "$output"
