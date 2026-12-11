# Build a REA Ghidra checkpoint in stages

Use this guide when REA cannot finish the first whole-program analysis of a large executable in one run.
The scripts in [`scripts/rea-staged/`](../scripts/rea-staged/) run the same stock Ghidra analysis that REA runs.
They save the Ghidra project after each stage and publish the result in the REA checkpoint format.
A REA session with `REA_GHIDRA_CHECKPOINT_DIR` then restores it like a checkpoint that REA saved.

This is the only approved case where Ghidra runs outside REA. Inspect and decompile through REA after the checkpoint exists.

## Why stages

REA saves its first checkpoint only after all auto-analysis finishes in one Ghidra process.
For Minecraft.Windows.exe 1.26.60.5 (323 MB), that takes about 12 hours.
Every failure in that time discards all work.
Two runs with a 40 GB heap finished analysis and then failed at the final save with `Can't checkpoint with locked buffers (1 locks found)`.

The cause is most likely memory, not a lock.
Ghidra records each changed address in the change set of the open transaction (the set of changes that a save writes).
A Ghidra script holds one transaction from start to end, and so does one headless analysis run.
In the staged build, the stage with priorities 800 to 899 failed with `OutOfMemoryError` in `ProgramDBChangeSet.endTransaction`, at the same point as the failed REA runs.

The staged build keeps the work of each finished stage.
If a stage fails, a second run continues after the last saved stage.
Small stages also keep each transaction small.

## How the build matches REA

REA 7.0 makes the first checkpoint of a Linux PE or ELF target in this sequence:

1. It imports the executable with the default loader, as `target-<first 12 hex digits of the SHA-256>.bin`.
2. It runs auto-analysis with the default Ghidra analyzers and a private Ghidra user home.
3. It runs `ReaGhidraNoReturnFix.java` from the REA package.
4. It saves the program with `saveToPackedFile` as `program-<uuid>.gzf` in the checkpoint directory.
5. It writes `current.json`, which holds the target hash, the base analysis profile digest and the SHA-256 of the `.gzf`.

The checkpoint directory name is the SHA-256 of the JSON array `[target_sha256, base_profile_digest]`.
REA refuses a manifest when its target hash or profile digest is different from the session profile.

The staged build does the same steps with these differences:

- It imports with `-noanalysis` and saves the project before analysis starts.
- It runs analysis in bands of the Ghidra analyzer priority, 100 values per band. Analyzers with priority 1000 or more share the last band.
- From priority 800 up, each priority value is a separate stage.
- The `Create Address Tables` analyzer (priority 899) runs over 160 slices of loaded memory, each about 2 MB.
- Each band schedules its default analyzers over the whole program, like `reAnalyzeAll`. The default analyzers of earlier bands stay on, so they handle the changes that the band makes.
- After the last band, it restores the default analyzer configuration and marks the program as analyzed.
- It runs `ReaStagedNoReturnFix.java` in place of the REA script. See [The no-return fix](#the-no-return-fix).
- The export ends the transaction of the script before `saveToPackedFile`, because Ghidra refuses to pack a program while a transaction is open.

Ghidra always runs the queued task with the lowest priority number first.
Thus the order of work stays close to a single run, but the results are not guaranteed to be identical.

A slice limits only where `Create Address Tables` starts a table.
The analyzer reads a table past the end of its slice, and the next slice skips the bytes that are already defined.
The analyzer finds one table, then schedules itself again for the rest of its range.
Over the vtables in `.rdata`, one transaction collected tens of thousands of these passes and ran out of a 40 GB heap on a 20 MB slice.
With 2 MB slices, no process used more than about 3 GB.

## The no-return fix

REA runs `ReaGhidraNoReturnFix.java` after auto-analysis.
The script clears wrong no-return flags (the mark for a function that never returns to its caller).
Then it re-disassembles the call sites after each cleared function and refits the body of each caller.
The REA script refits the caller once for each call site.
On Minecraft.Windows.exe 1.26.60.5, it found 329,409 call sites in 103,541 callers, and it did not finish in more than 7 hours.

`ReaStagedNoReturnFix.java` is a copy of the REA 7.0.0 script that works in rounds.
A round re-disassembles all call sites of the functions that were cleared so far.
Then it refits each caller once.
If a refit shows that a caller returns, the next round repairs the call sites of that caller.
The copy finished in 15 minutes and prints its progress.

`run-staged.sh` stops if the REA script in `REA_STAGED_BRIDGE_DIR` is different from the version that the copy came from.
In that case, port the change to `ReaStagedNoReturnFix.java` and update `NO_RETURN_FIX_SHA` in `run-staged.sh`.

## Find the base profile digest

The base profile digest changes when the REA version, the Ghidra version or the REA analysis profile changes.
REA does not print it. To get it, run REA once from a copy of its package that prints it:

1. Copy the `rea-agents` package that `bun run rea` uses to a temporary directory.
2. In `dist/ghidra/GhidraCheckpoint.js` and in the `dist/cli-runtime/` chunk that contains `resolveGhidraCheckpoint`, print `profile.digest` at the start of that function and exit.
3. Run the REA command that opens the target with `REA_GHIDRA_CHECKPOINT_DIR` set, with `REA_CLI` pointing to `scripts/rea.mjs` in the copy.
4. Make sure that the SHA-256 of `[target_sha256, digest]` is the name of the checkpoint directory that REA created.

For Minecraft.Windows.exe 1.26.60.5 with REA 7.0.0 and Ghidra 12.2, the values are:

| Value | Digest |
| --- | --- |
| Target SHA-256 | `988f6a61403b4381aa41e6c66d64cce441b14e561a9b10f647c2758ef3f2672a` |
| Base profile digest | `fbf231c110995c601da43f7645b6d4d227493dcab9d1ed22146a4cb87afd0691` |
| Checkpoint directory | `6ecf017fea4005d23bff60383c80a86a3d5af29ba30b90aa98306e957edcb653` |

## Run the build

The build needs Ghidra 12.2, Python 3 and the `bridge/ghidra` directory of the same REA package.
Run it under `systemd-run` or another supervisor, because it takes about 15 hours:

```bash
systemd-run --user --unit=stackanvil-rea-staged --collect \
  --setenv=GHIDRA_INSTALL_DIR=$HOME/.local/opt/ghidra_12.2_PUBLIC \
  --setenv=GHIDRA_HEADLESS_MAXMEM=40G \
  --setenv=REA_STAGED_TARGET=$HOME/.local/share/stackanvil/rea/artifacts/<sha256>/artifact \
  --setenv=REA_STAGED_BASE_PROFILE_DIGEST=<digest> \
  --setenv=REA_STAGED_BRIDGE_DIR=<rea-agents package>/bridge/ghidra \
  "$PWD/scripts/rea-staged/run-staged.sh"
```

The script writes its logs, stage markers and the exported `.gzf` to `~/.local/share/stackanvil/rea/staged-build/<first 12 hex digits>/`.
Read `logs/runner.log` there for the progress of each stage.
The Ghidra project goes to `~/ghidra-projects/`, because Ghidra rejects a project path that contains a directory name with a leading dot, such as `.local`.
Set `REA_STAGED_BUILD_DIR` or `REA_STAGED_PROJECT_DIR` to use other locations.

Use a heap of 40 GB. One REA run with a heap of 32 GB or less failed in the `Create Address Tables` analyzer with `OutOfMemoryError`.
Do not update the Java packages while a stage runs. A running JVM cannot start Ghidra's decompiler process after a Java update.

For Minecraft.Windows.exe 1.26.60.5 on a laptop with 62 GB of RAM, the longest stages took this time:

| Stage | Time |
| --- | --- |
| 300 to 399, with `Non-Returning Functions - Discovered` | 7 h 23 min |
| 600 to 699, with the reference analyzers | 2 h 13 min |
| 899, `Create Address Tables`, all slices | 1 h 32 min |
| 1000 and up, `Variadic Function Signature Override` | 1 h 13 min |
| 801, `Apply Data Archives` | 29 min |
| No-return fix | 15 min |

## Resume after a failure

If a stage fails, `logs/runner.log` names the stage and the first `ERROR REPORT` line.
The full output of the stage is in `logs/<stage>.out`.
After you correct the cause, run the same command again. The script skips the stages that have a marker in `state/`.

If you stop a stage, Ghidra can leave `<project>.lock` and `<project>.lock~` in the project directory.
Make sure that no Ghidra process uses the project, then delete the two files before the next run.

The publish step refuses to replace an existing `current.json`.
To publish a new build, move the old checkpoint directory away first.

## Use the checkpoint

After the publish step, run REA as usual with `REA_GHIDRA_CHECKPOINT_DIR` set to the checkpoint root.
REA restores the program without auto-analysis.
Make sure that the first session reports a restored program and does not start a new analysis.
For example, `bun run rea decompile --va 0x140e6be40` restored the Minecraft.Windows.exe 1.26.60.5 checkpoint and returned pseudocode in about 30 seconds.
