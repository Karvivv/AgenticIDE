#!/usr/bin/env bash
# PRF-1.2 / PRF-1.4: launch the installed app on this repo with a Java file open, five times (the first run
# creates the CDS archive), and check the best warm launch-to-window time and the worst resident memory against
# the budget. The median and an empty-Swing-window baseline are printed too, since a busy machine skews timings.
set -euo pipefail
cd "$(dirname "$0")/.."

MAX_STARTUP_MS=1000
MAX_RSS_MB=350
work="$(mktemp -d "${TMPDIR:-/tmp}/agenticide-bench.XXXXXX")"
trap 'rm -rf "$work"' EXIT

AGENTICIDE_APPS="$work/Applications" AGENTICIDE_BIN="$work/bin" bash dist/install.sh dist/AgenticIDE.jar >/dev/null
launcher="$work/Applications/AgenticIDE.app/Contents/MacOS/AgenticIDE"
jdk="$(cat "$work/Applications/AgenticIDE.app/Contents/Resources/java_home")"
"$jdk/bin/java" scripts/prefs-snapshot.java >"$work/prefs-before.txt"
file="$PWD/src/main/java/ide/java/JavaAnalyzer.java"

best_start=999999
worst_rss=0
RUNS=5
warm=()
for run in $(seq 1 $RUNS); do
  out="$work/run$run.txt"
  AGENTICIDE_JAVA_OPTS="-Dide.bench=true" "$launcher" "$file" >"$out" 2>&1 &
  pid=$!
  for _ in $(seq 1 300); do grep -q "BENCH ready" "$out" 2>/dev/null && break; sleep 0.1; done
  sleep 1 # let the heap settle after analysis
  rss_kb="$(ps -o rss= -p "$pid" | tr -d ' ')"
  # Bench mode quits by itself (so the JVM writes its CDS archive); kill only if it hangs.
  for _ in $(seq 1 100); do kill -0 "$pid" 2>/dev/null || break; sleep 0.1; done
  kill "$pid" 2>/dev/null || true
  wait "$pid" 2>/dev/null || true
  start="$(grep -oE 'startup_ms=[0-9]+' "$out" | cut -d= -f2)"
  analysis="$(grep -oE 'analysis_ms=[0-9]+' "$out" | cut -d= -f2 || true)"
  [ -n "$start" ] || { cat "$out"; echo "FAIL: no startup time" >&2; exit 1; }
  rss_mb=$((rss_kb / 1024))
  echo "run $run: window ${start} ms, first analysis ${analysis:-?} ms, RSS ${rss_mb} MB"
  if [ "$run" -gt 1 ]; then
    warm+=("$start")
    if [ "$start" -lt "$best_start" ]; then best_start="$start"; fi
  fi
  if [ "$rss_mb" -gt "$worst_rss" ]; then worst_rss="$rss_mb"; fi
done

# PRF-1.6: the runs above must not have changed the user's own settings (last folder, windows, sessions).
"$jdk/bin/java" scripts/prefs-snapshot.java >"$work/prefs-after.txt"
if ! diff -q "$work/prefs-before.txt" "$work/prefs-after.txt" >/dev/null; then
  diff "$work/prefs-before.txt" "$work/prefs-after.txt" | sed 's/session\.[0-9a-f]*=.*/session.…/' >&2
  echo "PRF-1.6 FAIL: the benchmark changed the user's AgenticIDE settings (or the app was used meanwhile)" >&2
  exit 1
fi

# Context: an empty Swing window on the same JDK and flags, warm. The machine's own floor for PRF-1.2.
mkdir -p "$work/bare"
cat >"$work/bare/Bare.java" <<'JAVA'
public class Bare {
  public static void main(String[] a) {
    javax.swing.SwingUtilities.invokeLater(() -> {
      try { javax.swing.UIManager.setLookAndFeel(javax.swing.UIManager.getSystemLookAndFeelClassName()); } catch (Exception e) {}
      javax.swing.JFrame f = new javax.swing.JFrame("bare");
      f.setSize(400, 300);
      f.addWindowListener(new java.awt.event.WindowAdapter() {
        @Override public void windowOpened(java.awt.event.WindowEvent e) {
          System.out.println(System.currentTimeMillis() - ProcessHandle.current().info().startInstant().get().toEpochMilli());
          System.exit(0);
        }
      });
      f.setVisible(true);
    });
  }
}
JAVA
"$jdk/bin/javac" -d "$work/bare" "$work/bare/Bare.java"
(cd "$work/bare" && "$jdk/bin/jar" cf bare.jar Bare*.class)
bare_best=999999
for run in 1 2 3; do
  ms="$("$jdk/bin/java" -XX:+UseSerialGC -XX:+AutoCreateSharedArchive -XX:SharedArchiveFile="$work/bare.jsa" -cp "$work/bare/bare.jar" Bare 2>/dev/null)"
  if [ "$run" -gt 1 ] && [ "$ms" -lt "$bare_best" ]; then bare_best="$ms"; fi
done
echo "baseline: empty Swing window, warm: ${bare_best} ms (machine load: $(uptime | sed 's/.*load averages*: //'))"

median="$(printf '%s\n' "${warm[@]}" | sort -n | awk '{a[NR]=$1} END {print a[int((NR+1)/2)]}')"
echo "warm starts: ${warm[*]} ms (median ${median} ms)"

status=0
if [ "$best_start" -le "$MAX_STARTUP_MS" ]; then echo "PRF-1.2 pass: warm start ${best_start} ms <= ${MAX_STARTUP_MS} ms"
else echo "PRF-1.2 FAIL: warm start ${best_start} ms > ${MAX_STARTUP_MS} ms"; status=1; fi
if [ "$worst_rss" -le "$MAX_RSS_MB" ]; then echo "PRF-1.4 pass: RSS ${worst_rss} MB <= ${MAX_RSS_MB} MB"
else echo "PRF-1.4 FAIL: RSS ${worst_rss} MB > ${MAX_RSS_MB} MB"; status=1; fi
exit "$status"
