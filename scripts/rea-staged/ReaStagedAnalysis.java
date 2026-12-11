// Staged stock Ghidra auto-analysis for a REA owned checkpoint.
// Modes:
//   list                 print analyzers with priority and default enablement
//   band <lo> <hi> [<part> <parts>]
//                        schedule default-enabled analyzers with lo <= priority <= hi over the
//                        whole program, keep every default analyzer with priority <= hi enabled
//                        for follow-on events, and run analysis to completion. With part and
//                        parts, schedule only part (1-based) of parts equal slices of loaded
//                        memory, so one heavy analyzer can run in several processes.
//   finish               restore default analyzer enablement and mark the program analyzed
//   export <path>        write the program as a packed .gzf
import ghidra.app.plugin.core.analysis.AutoAnalysisManager;
import ghidra.app.script.GhidraScript;
import ghidra.app.services.Analyzer;
import ghidra.framework.options.Options;
import ghidra.program.model.address.AddressRange;
import ghidra.program.model.address.AddressSet;
import ghidra.program.model.address.AddressSetView;
import ghidra.program.model.listing.Program;
import ghidra.program.util.GhidraProgramUtilities;
import ghidra.util.classfinder.ClassSearcher;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ReaStagedAnalysis extends GhidraScript {
  @Override
  public void run() throws Exception {
    String[] args = getScriptArgs();
    String mode = args[0];
    Options options = currentProgram.getOptions(Program.ANALYSIS_PROPERTIES);
    List<Analyzer> analyzers = new ArrayList<>();
    for (Analyzer analyzer : ClassSearcher.getInstances(Analyzer.class)) {
      if (analyzer.canAnalyze(currentProgram)) analyzers.add(analyzer);
    }
    analyzers.sort(Comparator.comparingInt((Analyzer a) -> a.getPriority().priority())
        .thenComparing(Analyzer::getName));
    AutoAnalysisManager manager = AutoAnalysisManager.getAnalysisManager(currentProgram);

    switch (mode) {
      case "list" -> {
        for (Analyzer analyzer : analyzers) {
          println(String.format("STAGED-ANALYZER\t%d\t%s\t%s\t%s",
              analyzer.getPriority().priority(),
              analyzer.getDefaultEnablement(currentProgram),
              analyzer.getAnalysisType().getName(),
              analyzer.getName()));
        }
      }
      case "band" -> {
        int low = Integer.parseInt(args[1]);
        int high = Integer.parseInt(args[2]);
        List<String> scheduled = new ArrayList<>();
        for (Analyzer analyzer : analyzers) {
          int priority = analyzer.getPriority().priority();
          boolean enabled = analyzer.getDefaultEnablement(currentProgram) &&
              priority >= low && priority <= high;
          options.setBoolean(analyzer.getName(), enabled);
          if (enabled) scheduled.add(analyzer.getName());
        }
        AddressSetView slice = null;
        String label = low + ".." + high;
        if (args.length >= 5) {
          int part = Integer.parseInt(args[3]);
          int parts = Integer.parseInt(args[4]);
          slice = slice(currentProgram.getMemory().getLoadedAndInitializedAddressSet(), part, parts);
          label += " part " + part + "/" + parts + " " + slice.getMinAddress() + ".." +
              slice.getMaxAddress();
        }
        println("STAGED-BAND " + label + " scheduling " + scheduled);
        if (scheduled.isEmpty()) return;
        manager.initializeOptions();
        manager.reAnalyzeAll(slice);
        for (Analyzer analyzer : analyzers) {
          options.setBoolean(analyzer.getName(), analyzer.getDefaultEnablement(currentProgram) &&
              analyzer.getPriority().priority() <= high);
        }
        manager.initializeOptions();
        long started = System.nanoTime();
        manager.startAnalysis(monitor);
        println("STAGED-BAND " + label + " analyzed in " +
            (System.nanoTime() - started) / 1_000_000_000L + " s");
      }
      case "finish" -> {
        for (Analyzer analyzer : analyzers) {
          options.setBoolean(analyzer.getName(), analyzer.getDefaultEnablement(currentProgram));
        }
        manager.initializeOptions();
        GhidraProgramUtilities.markProgramAnalyzed(currentProgram);
        println("STAGED-FINISH restored default analyzer enablement");
      }
      case "export" -> {
        File output = new File(args[1]);
        if (output.exists()) throw new IllegalStateException("Export already exists: " + output);
        // A packed save refuses to run inside the transaction every script holds. Export
        // changes nothing, so end it without a commit.
        end(false);
        currentProgram.saveToPackedFile(output, monitor);
        println("STAGED-EXPORT " + output);
      }
      default -> throw new IllegalArgumentException("Unknown mode " + mode);
    }
  }

  // Slice part (1-based) of parts from the set, with about the same number of addresses each.
  private static AddressSetView slice(AddressSetView all, int part, int parts) {
    if (part < 1 || part > parts) throw new IllegalArgumentException("Bad part " + part + "/" + parts);
    long total = all.getNumAddresses();
    long first = total * (part - 1) / parts;
    long end = total * part / parts;
    AddressSet result = new AddressSet();
    long offset = 0;
    for (AddressRange range : all) {
      long length = range.getLength();
      long from = Math.max(first, offset);
      long to = Math.min(end, offset + length);
      if (from < to) {
        result.add(range.getMinAddress().add(from - offset), range.getMinAddress().add(to - offset - 1));
      }
      offset += length;
    }
    return result;
  }
}
