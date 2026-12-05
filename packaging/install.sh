#!/bin/bash
# AgenticIDE installer for macOS (PLT-2.1, D6).
#
#   bash install.sh [path/to/AgenticIDE.jar]
#
# Creates ~/Applications/AgenticIDE.app and the command `agenticide` in ~/.local/bin.
# Needs a JDK 21 or newer (a full JDK, since intellisense uses its compiler): brew install openjdk@21
# Nothing is downloaded and nothing outside those two places is changed.
set -euo pipefail

VERSION="0.1.0"
APPS_DIR="${AGENTICIDE_APPS:-$HOME/Applications}"
BIN_DIR="${AGENTICIDE_BIN:-$HOME/.local/bin}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

find_jar() {
  local c
  for c in "${1:-}" "$HERE/AgenticIDE.jar" "$PWD/AgenticIDE.jar" "$HOME/Downloads/AgenticIDE.jar"; do
    if [ -n "$c" ] && [ -f "$c" ]; then echo "$c"; return 0; fi
  done
  return 1
}

# A usable JAVA_HOME: Java 21+ with the jdk.compiler module.
jdk_ok() {
  local jh="$1" v
  [ -n "$jh" ] && [ -x "$jh/bin/java" ] || return 1
  v="$("$jh/bin/java" -XshowSettings:properties -version 2>&1 | awk -F'= ' '/java.specification.version/ {print $2; exit}')"
  [ -n "$v" ] || return 1
  [ "${v%%.*}" -ge 21 ] 2>/dev/null || return 1
  "$jh/bin/java" --list-modules 2>/dev/null | grep -q '^jdk.compiler@' || return 1
}

find_jdk() {
  local c
  for c in "${AGENTICIDE_JAVA_HOME:-}" "${JAVA_HOME:-}" "$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)" \
    /opt/homebrew/opt/openjdk/libexec/openjdk.jdk/Contents/Home \
    /opt/homebrew/opt/openjdk@*/libexec/openjdk.jdk/Contents/Home \
    /usr/local/opt/openjdk/libexec/openjdk.jdk/Contents/Home \
    /usr/local/opt/openjdk@*/libexec/openjdk.jdk/Contents/Home \
    /Library/Java/JavaVirtualMachines/*/Contents/Home; do
    if jdk_ok "$c"; then echo "$c"; return 0; fi
  done
  return 1
}

if ! JAR="$(find_jar "${1:-}")"; then
  echo "AgenticIDE.jar not found. Put it next to install.sh (or in Downloads), or pass its path." >&2
  exit 1
fi

if ! JDK="$(find_jdk)"; then
  cat >&2 <<'MSG'
AgenticIDE needs a JDK 21 or newer (the full JDK: intellisense uses its compiler).
Install one, then run this script again:
  brew install openjdk@21          (with Homebrew, https://brew.sh)
or install a JDK 21+ from https://adoptium.net
MSG
  exit 1
fi

APP="$APPS_DIR/AgenticIDE.app"
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources" "$BIN_DIR"
cp "$JAR" "$APP/Contents/Resources/AgenticIDE.jar"
printf '%s\n' "$JDK" > "$APP/Contents/Resources/java_home"
cat > "$APP/Contents/Resources/THIRD-PARTY-NOTICES.txt" <<'NOTICES'
AgenticIDE includes FlatLaf 3.8 (https://www.formdev.com/flatlaf/)
Copyright (C) 2019-2026 FormDev Software GmbH. Licensed under the Apache License, Version 2.0.
The licence text is inside AgenticIDE.jar at META-INF/LICENSE, and at https://www.apache.org/licenses/LICENSE-2.0
NOTICES

# The icon (PLT-3.2): drawn by the app's own code at every size macOS wants, packed with iconutil. Optional:
# without it the app still installs, with the generic icon.
ICONSET="$(mktemp -d "${TMPDIR:-/tmp}/agenticide-icon.XXXXXX")/AgenticIDE.iconset"
if "$JDK/bin/java" -Djava.awt.headless=true -cp "$APP/Contents/Resources/AgenticIDE.jar" ide.app.AppIcon "$ICONSET" \
    && iconutil -c icns -o "$APP/Contents/Resources/AgenticIDE.icns" "$ICONSET" 2>/dev/null; then
  :
else
  echo "  Note: could not build the app icon; using the generic one." >&2
fi
rm -rf "$(dirname "$ICONSET")"

cat > "$APP/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>CFBundleName</key><string>AgenticIDE</string>
  <key>CFBundleDisplayName</key><string>AgenticIDE</string>
  <key>CFBundleIdentifier</key><string>local.agenticide</string>
  <key>CFBundleExecutable</key><string>AgenticIDE</string>
  <key>CFBundleIconFile</key><string>AgenticIDE</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>$VERSION</string>
  <key>CFBundleVersion</key><string>$VERSION</string>
  <key>LSMinimumSystemVersion</key><string>12.0</string>
  <key>NSHighResolutionCapable</key><true/>
  <key>CFBundleDocumentTypes</key>
  <array>
    <dict>
      <key>CFBundleTypeName</key><string>Folder or text file</string>
      <key>CFBundleTypeRole</key><string>Editor</string>
      <key>LSHandlerRank</key><string>Alternate</string>
      <key>LSItemContentTypes</key>
      <array>
        <string>public.folder</string>
        <string>public.text</string>
        <string>public.source-code</string>
        <string>net.daringfireball.markdown</string>
      </array>
    </dict>
  </array>
</dict>
</plist>
PLIST

cat > "$APP/Contents/MacOS/AgenticIDE" <<'LAUNCHER'
#!/bin/bash
# AgenticIDE launcher. A small JVM on purpose (PRF-1.1): Serial GC, 512 MB heap cap, idle heap returned to the
# OS, and a class-data-sharing archive written when the app quits normally, for a fast warm start (the JVM
# recreates it itself when the jar or JDK changes).
CONTENTS="$(cd "$(dirname "$0")/.." && pwd)"
JDK="$(cat "$CONTENTS/Resources/java_home" 2>/dev/null)"
[ -x "$JDK/bin/java" ] || JDK="$(/usr/libexec/java_home -v 21+ 2>/dev/null)"
CACHE="$HOME/Library/Caches/AgenticIDE"
mkdir -p "$CACHE"
# One archive per install location: an archive only matches the jar path it was made from.
ARCHIVE="$CACHE/agenticide-$(printf '%s' "$CONTENTS" | cksum | cut -d' ' -f1).jsa"
exec "$JDK/bin/java" \
  -XX:+UseSerialGC -Xms32m -Xmx512m -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=30 -Xss1m \
  -XX:+AutoCreateSharedArchive -XX:SharedArchiveFile="$ARCHIVE" \
  -Xdock:name=AgenticIDE -Xdock:icon="$CONTENTS/Resources/AgenticIDE.icns" -Dapple.awt.application.name=AgenticIDE \
  -Dagenticide.bundled=true \
  $AGENTICIDE_JAVA_OPTS \
  -jar "$CONTENTS/Resources/AgenticIDE.jar" "$@"
LAUNCHER
chmod +x "$APP/Contents/MacOS/AgenticIDE"

cat > "$BIN_DIR/agenticide" <<CLI
#!/bin/bash
# Opens AgenticIDE: agenticide [path]. Without a path it reopens the last folder (WSP-1.7); "agenticide ." opens
# the current one. "agenticide --channel" is the Claude Code channel that Claude Code starts itself (REV-2, D17):
# a small headless JVM that passes review comments from AgenticIDE into the session.
if [ "\${1:-}" = "--channel" ]; then
  JDK="\$(cat "$APP/Contents/Resources/java_home" 2>/dev/null)"
  [ -x "\$JDK/bin/java" ] || JDK="\$(/usr/libexec/java_home -v 21+ 2>/dev/null)"
  exec "\$JDK/bin/java" -XX:+UseSerialGC -Xms8m -Xmx32m -XX:TieredStopAtLevel=1 -Xss512k -Djava.awt.headless=true \\
    \$AGENTICIDE_JAVA_OPTS -cp "$APP/Contents/Resources/AgenticIDE.jar" ide.review.ChannelBridge
fi
if [ \$# -eq 0 ]; then
  nohup "$APP/Contents/MacOS/AgenticIDE" >/dev/null 2>&1 &
  exit 0
fi
target="\$1"
if [ ! -e "\$target" ]; then echo "agenticide: no such file or folder: \$target" >&2; exit 1; fi
abs="\$(cd "\$(dirname "\$target")" && pwd)/\$(basename "\$target")"
nohup "$APP/Contents/MacOS/AgenticIDE" "\$abs" >/dev/null 2>&1 &
CLI
chmod +x "$BIN_DIR/agenticide"

xattr -dr com.apple.quarantine "$APP" 2>/dev/null || true
touch "$APP" # Finder re-reads the icon
LSREGISTER=/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister
[ -x "$LSREGISTER" ] && [ -z "${AGENTICIDE_APPS:-}" ] && "$LSREGISTER" -f "$APP" >/dev/null 2>&1 || true

echo "Installed AgenticIDE $VERSION"
echo "  App:      $APP   (open it from Finder or Spotlight)"
echo "  Terminal: agenticide [path]   (no path: reopens the last folder)"
echo "  Claude:   send review comments to Claude Code: see Help > Connect Claude Code in the app"
echo "  JDK:      $JDK"
case ":$PATH:" in
  *":$BIN_DIR:"*) ;;
  *) echo "  Note: add $BIN_DIR to your PATH to use 'agenticide':  echo 'export PATH=\"$BIN_DIR:\$PATH\"' >> ~/.zshrc" ;;
esac
