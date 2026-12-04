#!/usr/bin/env bash
# Builds dist/agenticide-install.txt: one plain-text shell script that carries AgenticIDE's Java sources and the
# installer, compiles the sources with the user's own JDK (javac + jar, no Bazel) and installs the app (D6).
# Plain text so it can be shared where binaries can't (a Claude artifact), and read before it is run.
set -euo pipefail
cd "$(dirname "$0")/.."

out=dist/agenticide-install.txt
mkdir -p dist
# FlatLaf (ADR-0002) travels inside the text as base64, checked against the same SHA-256 pin as the Bazel build.
FLATLAF_SHA256="$(sed -n '/name = "flatlaf"/,/)/s/.*sha256 = "\([0-9a-f]*\)".*/\1/p' MODULE.bazel)"
flatlaf_jar="$(bazel info output_base 2>/dev/null)/external/+http_jar+flatlaf/jar/downloaded.jar"
[ -f "$flatlaf_jar" ] || { echo "FlatLaf jar not found; run 'make build' first" >&2; exit 1; }
[ "$(shasum -a 256 "$flatlaf_jar" | cut -d' ' -f1)" = "$FLATLAF_SHA256" ] || { echo "FlatLaf jar checksum mismatch" >&2; exit 1; }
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
  echo "base64 -D > \"\$work/flatlaf.jar\" <<'AGENTICIDE_FLATLAF_END'"
  base64 -b 76 -i "$flatlaf_jar"
  echo "AGENTICIDE_FLATLAF_END"
  echo "echo \"$FLATLAF_SHA256  \$work/flatlaf.jar\" | shasum -a 256 -c - >/dev/null || { echo 'The embedded FlatLaf library is damaged' >&2; exit 1; }"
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
"$JDK/bin/javac" --release 21 -proc:none -nowarn -cp "$work/flatlaf.jar" -d "$work/classes" @"$work/sources.txt"
# One jar, like the Bazel build: FlatLaf's classes merged in (it is a multi-release jar; its module-info is dropped).
(cd "$work/classes" && "$JDK/bin/jar" xf "$work/flatlaf.jar" && rm -f module-info.class META-INF/MANIFEST.MF)
printf 'Multi-Release: true\n' > "$work/manifest.txt"
"$JDK/bin/jar" --create --file "$work/AgenticIDE.jar" --manifest "$work/manifest.txt" --main-class ide.app.Main -C "$work/classes" .
AGENTICIDE_JAVA_HOME="$JDK" bash "$work/install.sh" "$work/AgenticIDE.jar"
TAIL
} > "$out"
chmod 644 "$out"
echo "$out: $(wc -c < "$out" | tr -d ' ') bytes, $(find src/main/java -name '*.java' | wc -l | tr -d ' ') sources"
