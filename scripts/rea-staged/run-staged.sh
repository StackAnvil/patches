#!/bin/bash
# Build a REA owned Ghidra checkpoint in resumable stages. See docs/rea-staged-checkpoint.md.
# Each stage runs in its own Ghidra process and saves the project. A finished stage
# leaves a marker in state/, so a rerun continues after the last saved stage.
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
GHIDRA="${GHIDRA_INSTALL_DIR:?set GHIDRA_INSTALL_DIR}"
TARGET="${REA_STAGED_TARGET:?set REA_STAGED_TARGET to the original executable}"
BASE_PROFILE_DIGEST="${REA_STAGED_BASE_PROFILE_DIGEST:?set REA_STAGED_BASE_PROFILE_DIGEST}"
BRIDGE_DIR="${REA_STAGED_BRIDGE_DIR:?set REA_STAGED_BRIDGE_DIR to REA bridge/ghidra}"
CHECKPOINT_ROOT="${REA_STAGED_CHECKPOINT_ROOT:-$HOME/.local/share/stackanvil/rea/ghidra-checkpoints}"
export GHIDRA_HEADLESS_MAXMEM="${GHIDRA_HEADLESS_MAXMEM:-40G}"

TARGET_SHA=$(sha256sum "$TARGET" | cut -c1-64)
CHECKPOINT_KEY=$(python3 -I -c 'import hashlib, json, sys
print(hashlib.sha256(json.dumps(sys.argv[1:], separators=(",", ":")).encode()).hexdigest())' \
  "$TARGET_SHA" "$BASE_PROFILE_DIGEST")
CHECKPOINT_DIR="$CHECKPOINT_ROOT/$CHECKPOINT_KEY"
# REA imports a copy with this name, and the program keeps it.
PROGRAM="target-${TARGET_SHA:0:12}.bin"
PROJECT=rea-staged
SB="${REA_STAGED_BUILD_DIR:-$HOME/.local/share/stackanvil/rea/staged-build/${TARGET_SHA:0:12}}"
# Ghidra rejects project paths with a component that starts with a dot.
PROJECT_DIR="${REA_STAGED_PROJECT_DIR:-$HOME/ghidra-projects/stackanvil-rea-${TARGET_SHA:0:12}}"

mkdir -p "$PROJECT_DIR" "$SB/state" "$SB/logs" "$SB/home" "$SB/tmp" "$SB/out" "$SB/input" "$SB/scripts"
cp "$HERE/ReaStagedAnalysis.java" "$BRIDGE_DIR/ReaGhidraNoReturnFix.java" "$SB/scripts/"
[ -e "$SB/input/$PROGRAM" ] || cp --reflink=auto "$TARGET" "$SB/input/$PROGRAM"
# REA runs Ghidra with a private user home, so analysis starts from default options.
export JDK_JAVA_OPTIONS="-Duser.home=$SB/home -Djava.io.tmpdir=$SB/tmp -XX:-UsePerfData"

log() { echo "$(date '+%F %T') $*" | tee -a "$SB/logs/runner.log"; }

check() {
  local stage=$1 pattern=$2
  if grep -q "ERROR REPORT" "$SB/logs/$stage.out"; then
    log "FAILED $stage: $(grep -m1 'ERROR REPORT' "$SB/logs/$stage.out")"
    exit 1
  fi
  if ! grep -q "$pattern" "$SB/logs/$stage.out"; then
    log "FAILED $stage: missing '$pattern' in logs/$stage.out"
    exit 1
  fi
}

run_stage() {
  local stage=$1 pattern=$2
  shift 2
  if [ -e "$SB/state/$stage.done" ]; then
    log "skip $stage (done)"
    return
  fi
  log "start $stage"
  local started=$SECONDS
  "$GHIDRA/support/analyzeHeadless" "$PROJECT_DIR" "$PROJECT" "$@" \
    -log "$SB/logs/$stage.ghidra.log" -scriptlog "$SB/logs/$stage.script.log" \
    -scriptPath "$SB/scripts" > "$SB/logs/$stage.out" 2>&1 || true
  check "$stage" "$pattern"
  touch "$SB/state/$stage.done"
  log "done $stage in $((SECONDS - started)) s"
}

process=(-process "$PROGRAM" -noanalysis)

run_stage 00-import "Save succeeded" -import "$SB/input/$PROGRAM" -noanalysis
run_stage 01-list "STAGED-ANALYZER" "${process[@]}" -readOnly -postScript ReaStagedAnalysis.java list

# One band per hundred of Ghidra's analysis priority scale, then everything from 1000 up.
grep -o 'STAGED-ANALYZER.*' "$SB/logs/01-list.out" | awk -F'\t' '$3=="true"{print $2}' |
  awk '{print ($1 >= 1000) ? 10 : int($1 / 100)}' | sort -n -u > "$SB/state/bands"
log "bands: $(tr '\n' ' ' < "$SB/state/bands")"

while read -r band; do
  if [ "$band" = 10 ]; then
    low=1000 high=2147483647
  else
    low=$((band * 100)) high=$((band * 100 + 99))
  fi
  run_stage "$(printf '1%02d-band-%d' "$band" "$low")" "Save succeeded" \
    "${process[@]}" -postScript ReaStagedAnalysis.java band "$low" "$high"
done < "$SB/state/bands"

run_stage 200-finish "Save succeeded" "${process[@]}" -postScript ReaStagedAnalysis.java finish
# REA runs this script after auto-analysis and before it saves the first checkpoint.
run_stage 210-noreturn "REA no-return fix" "${process[@]}" -postScript ReaGhidraNoReturnFix.java

GZF="$SB/out/program.gzf"
[ -e "$SB/state/220-export.done" ] || rm -f "$GZF"
run_stage 220-export "STAGED-EXPORT" "${process[@]}" -readOnly -postScript ReaStagedAnalysis.java export "$GZF"

if [ ! -e "$SB/state/230-publish.done" ]; then
  log "start 230-publish"
  python3 -I - "$GZF" "$CHECKPOINT_DIR" "$TARGET_SHA" "$BASE_PROFILE_DIGEST" <<'EOF'
import hashlib, json, os, sys, uuid
gzf, directory, target, profile = sys.argv[1:]
if os.path.exists(os.path.join(directory, "current.json")):
    sys.exit(f"{directory} already has a checkpoint; refusing to replace it")
os.makedirs(directory, mode=0o700, exist_ok=True)
name = f"program-{uuid.uuid4()}.gzf"
destination = os.path.join(directory, name)
digest = hashlib.sha256()
with open(gzf, "rb") as src, open(destination, "xb") as dst:
    os.fchmod(dst.fileno(), 0o600)
    while chunk := src.read(1 << 20):
        digest.update(chunk)
        dst.write(chunk)
    dst.flush()
    os.fsync(dst.fileno())
manifest = {"version": 2, "target_sha256": target, "base_profile_digest": profile,
            "source": {"file": name, "sha256": digest.hexdigest(), "kind": "initial-analysis"}}
temporary = os.path.join(directory, f".current-{uuid.uuid4()}.json")
with open(temporary, "x") as handle:
    os.fchmod(handle.fileno(), 0o600)
    handle.write(json.dumps(manifest, separators=(",", ":")))
    handle.flush()
    os.fsync(handle.fileno())
os.rename(temporary, os.path.join(directory, "current.json"))
print(destination)
EOF
  touch "$SB/state/230-publish.done"
  log "done 230-publish"
fi
log "checkpoint ready in $CHECKPOINT_DIR"
