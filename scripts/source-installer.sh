#!/usr/bin/env bash
# Builds dist/agenticide-install.txt: one plain-text shell script that carries AgenticIDE's Java sources and the
# installer, compiles the sources with the user's own JDK (javac + jar, no Bazel) and installs the app (D6).
# Plain text so it can be shared where binaries can't (a Claude artifact), and read before it is run.
set -euo pipefail
cd "$(dirname "$0")/.."

out=dist/agenticide-install.txt
mkdir -p dist
{
  cat <<'HEAD'
#!/bin/bash
# AgenticIDE 0.1.0 installer for macOS, from source.
#
#   bash agenticide-install.txt
#
# This file holds AgenticIDE's Java sources. It compiles them with your JDK 21+ (javac), then installs
# ~/Applications/AgenticIDE.app and the `agenticide` command in ~/.local/bin. No network access.
set -euo pipefail

work="$(mktemp -d "${TMPDIR:-/tmp}/agenticide-src.XXXXXX")"
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/src"
HEAD
  while IFS= read -r f; do
    rel="${f#src/main/java/}"
    echo "mkdir -p \"\$work/src/$(dirname "$rel")\""
    echo "cat > \"\$work/src/$rel\" <<'AGENTICIDE_SOURCE_END'"
    cat "$f"
    echo "AGENTICIDE_SOURCE_END"
  done < <(find src/main/java -name '*.java' | sort)
  echo "cat > \"\$work/install.sh\" <<'AGENTICIDE_SOURCE_END'"
  cat packaging/install.sh
  echo "AGENTICIDE_SOURCE_END"
  cat <<'TAIL'

# Find a JDK 21+ with the compiler, the same way the installer does.
eval "$(sed -n '/^jdk_ok()/,/^}/p; /^find_jdk()/,/^}/p' "$work/install.sh")"
if ! JDK="$(find_jdk)"; then
  cat >&2 <<'MSG'
AgenticIDE needs a JDK 21 or newer (the full JDK: it compiles itself and its intellisense uses the compiler).
Install one, then run this file again:
  brew install openjdk@21          (with Homebrew, https://brew.sh)
or install a JDK 21+ from https://adoptium.net
MSG
  exit 1
fi

echo "Compiling AgenticIDE with $JDK ..."
find "$work/src" -name '*.java' > "$work/sources.txt"
"$JDK/bin/javac" --release 21 -proc:none -nowarn -d "$work/classes" @"$work/sources.txt"
"$JDK/bin/jar" --create --file "$work/AgenticIDE.jar" --main-class ide.app.Main -C "$work/classes" .
AGENTICIDE_JAVA_HOME="$JDK" bash "$work/install.sh" "$work/AgenticIDE.jar"
TAIL
} > "$out"
chmod 644 "$out"
echo "$out: $(wc -c < "$out" | tr -d ' ') bytes, $(find src/main/java -name '*.java' | wc -l | tr -d ' ') sources"
