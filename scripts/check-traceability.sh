#!/usr/bin/env bash
# Every OpenSpec scenario ID must appear at the start of a test's name under src/test ("ID ..."), be listed in
# openspec/traceability-exemptions.txt with the script or check that verifies it, or (only while its change is in
# flight) be listed in openspec/changes/<change-id>/pending-scenarios.txt. Same rules as ~/sportshub (PLT-1.2).
set -euo pipefail
cd "$(dirname "$0")/.."

id_re='[A-Z]+-[0-9]+[a-z]?\.[0-9]+'
ids=$(grep -rhoE "^#### Scenario: $id_re" openspec --include=spec.md | awk '{print $3}' | sort -u)
exempt=$(grep -oE "^$id_re" openspec/traceability-exemptions.txt 2>/dev/null || true)
missing=0

pending=""
for file in openspec/changes/*/pending-scenarios.txt; do
  [ -e "$file" ] || continue
  change_dir=$(dirname "$file")
  [ "$(basename "$change_dir")" = archive ] && continue
  own=$(grep -rhoE "^#### Scenario: $id_re" "$change_dir/specs" --include=spec.md 2>/dev/null | awk '{print $3}' || true)
  for id in $(grep -oE "^$id_re" "$file" || true); do
    if ! grep -qxF "$id" <<<"$own"; then
      echo "::error file=$file::$id is not a scenario of $(basename "$change_dir"); only a change's own scenarios can be pending"
      missing=1
      continue
    fi
    pending+="$id"$'\n'
  done
done

has_test() {
  grep -rqF "\"$1 " src/test --include='*Test.java' 2>/dev/null
}

traced=0
exempted=0
for id in $ids; do
  if grep -qxF "$id" <<<"$exempt"; then exempted=$((exempted + 1)); continue; fi
  if has_test "$id"; then traced=$((traced + 1)); continue; fi
  if grep -qxF "$id" <<<"$pending"; then
    echo "::warning::Scenario $id is pending (not built yet; listed in its change's pending-scenarios.txt)"
    continue
  fi
  echo "::error::Scenario $id has no test (name a test \"$id ...\" or add it to openspec/traceability-exemptions.txt)"
  missing=1
done

for id in $pending; do
  if has_test "$id"; then
    echo "::error::Scenario $id has a test now; remove it from pending-scenarios.txt"
    missing=1
  fi
done

[ "$missing" -eq 0 ] && echo "$traced scenarios traced to tests, $exempted verified by scripts, $(grep -c . <<<"$pending" || true) pending."
exit "$missing"
