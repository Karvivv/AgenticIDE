#!/usr/bin/env bash
# PLT-2.1: install dist/ into a throwaway location and check the app bundle, the CLI and the no-JDK message.
set -euo pipefail
cd "$(dirname "$0")/.."

work="$(mktemp -d "${TMPDIR:-/tmp}/agenticide-install.XXXXXX")"
trap 'rm -rf "$work"' EXIT
fail() { echo "FAIL: $*" >&2; exit 1; }

AGENTICIDE_APPS="$work/Applications" AGENTICIDE_BIN="$work/bin" bash dist/install.sh dist/AgenticIDE.jar >"$work/out.txt"
app="$work/Applications/AgenticIDE.app"
[ -f "$app/Contents/Resources/AgenticIDE.jar" ] || fail "jar not installed"
[ -x "$app/Contents/MacOS/AgenticIDE" ] || fail "launcher not executable"
plutil -lint "$app/Contents/Info.plist" >/dev/null || fail "Info.plist invalid"
[ "$(plutil -extract CFBundleName raw "$app/Contents/Info.plist")" = AgenticIDE ] || fail "bundle name is not AgenticIDE"
[ -s "$app/Contents/Resources/AgenticIDE.icns" ] || fail "app icon missing (PLT-3.2)"
[ "$(plutil -extract CFBundleIconFile raw "$app/Contents/Info.plist")" = AgenticIDE ] || fail "Info.plist names no icon"
grep -q -- "-Xmx512m" "$app/Contents/MacOS/AgenticIDE" || fail "launcher lacks PRF-1.1 flags"
[ -x "$work/bin/agenticide" ] || fail "CLI not installed"
jdk="$(cat "$app/Contents/Resources/java_home")"
# REV-2.1/2.6: the CLI's --channel mode answers Claude Code's MCP handshake and leaves nothing behind when stdin closes.
init='{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18"}}'
chan="$(printf '%s\n' "$init" | AGENTICIDE_JAVA_OPTS="-Dagenticide.channels=$work/ch" "$work/bin/agenticide" --channel)"
printf '%s' "$chan" | grep -q '"claude/channel"' || { echo "$chan"; fail "agenticide --channel is not a Claude Code channel"; }
[ -z "$(ls -A "$work/ch" 2>/dev/null)" ] || fail "agenticide --channel left files behind"
"$jdk/bin/java" --list-modules | grep -q '^jdk.compiler@' || fail "chosen JDK has no compiler"

"$jdk/bin/java" scripts/prefs-snapshot.java >"$work/prefs-before.txt"
# The installed launcher really starts the app: bench mode prints its startup time and exits on our kill.
AGENTICIDE_JAVA_OPTS="-Dide.bench=true -Djava.awt.headless=false" "$app/Contents/MacOS/AgenticIDE" "$PWD" >"$work/run.txt" 2>&1 &
pid=$!
for _ in $(seq 1 100); do grep -q "BENCH ready" "$work/run.txt" 2>/dev/null && break; sleep 0.1; done
kill "$pid" 2>/dev/null || true
wait "$pid" 2>/dev/null || true
grep -q "BENCH ready" "$work/run.txt" || { cat "$work/run.txt"; fail "installed app did not start"; }
"$jdk/bin/java" scripts/prefs-snapshot.java >"$work/prefs-after.txt"
diff -q "$work/prefs-before.txt" "$work/prefs-after.txt" >/dev/null || fail "PRF-1.6: starting the app in bench mode changed the user's settings"

# Without a usable JDK the installer stops with instructions.
sed 's/^    if jdk_ok "\$c"; then/    if false; then/' dist/install.sh >"$work/install-nojdk.sh"
if AGENTICIDE_APPS="$work/A2" AGENTICIDE_BIN="$work/b2" bash "$work/install-nojdk.sh" dist/AgenticIDE.jar 2>"$work/err.txt"; then
  fail "installer succeeded without a JDK"
fi
grep -q "brew install openjdk@21" "$work/err.txt" || fail "no install hint without a JDK"
[ ! -e "$work/A2" ] || fail "partial install without a JDK"

# The plain-text source installer (what the Claude artifact hands out) compiles and installs the same app.
AGENTICIDE_APPS="$work/A3" AGENTICIDE_BIN="$work/b3" bash dist/agenticide-install.txt >"$work/src-out.txt" 2>&1 \
  || { cat "$work/src-out.txt"; fail "source installer failed"; }
[ -x "$work/A3/AgenticIDE.app/Contents/MacOS/AgenticIDE" ] || fail "source installer made no app"
[ -s "$work/A3/AgenticIDE.app/Contents/Resources/AgenticIDE.icns" ] || fail "source installer made no icon"
for a in "$app" "$work/A3/AgenticIDE.app"; do
  "$jdk/bin/jar" tf "$a/Contents/Resources/AgenticIDE.jar" | grep -q '^com/formdev/flatlaf/FlatLaf.class$' || fail "FlatLaf missing from $a"
  unzip -p "$a/Contents/Resources/AgenticIDE.jar" META-INF/MANIFEST.MF | grep -q 'Multi-Release: true' || fail "jar not multi-release: $a"
  [ -s "$a/Contents/Resources/THIRD-PARTY-NOTICES.txt" ] || fail "third-party notice missing: $a"
done
"$(cat "$work/A3/AgenticIDE.app/Contents/Resources/java_home")/bin/jar" tf "$work/A3/AgenticIDE.app/Contents/Resources/AgenticIDE.jar" \
  | grep -q 'ide/java/JavaAnalyzer.class' || fail "source-built jar is incomplete"

echo "PLT-2.1 install test passed ($(grep 'BENCH startup_ms' "$work/run.txt"))"
