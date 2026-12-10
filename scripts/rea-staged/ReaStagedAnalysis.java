// Staged stock Ghidra auto-analysis for a REA owned checkpoint.
// Modes:
//   list                 print analyzers with priority and default enablement
//   band <lo> <hi>       schedule default-enabled analyzers with lo <= priority <= hi over the
//                        whole program, keep every default analyzer with priority <= hi enabled
//                        for follow-on events, and run analysis to completion
//   finish               restore default analyzer enablement and mark the program analyzed
//   export <path>        write the program as a packed .gzf
import ghidra.app.plugin.core.analysis.AutoAnalysisManager;
import ghidra.app.script.GhidraScript;
import ghidra.app.services.Analyzer;
import ghidra.framework.options.Options;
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
        println("STAGED-BAND " + low + ".." + high + " scheduling " + scheduled);
        if (scheduled.isEmpty()) return;
        manager.initializeOptions();
        manager.reAnalyzeAll(null);
        for (Analyzer analyzer : analyzers) {
          options.setBoolean(analyzer.getName(), analyzer.getDefaultEnablement(currentProgram) &&
              analyzer.getPriority().priority() <= high);
        }
        manager.initializeOptions();
        long started = System.nanoTime();
        manager.startAnalysis(monitor);
        println("STAGED-BAND " + low + ".." + high + " analyzed in " +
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
        currentProgram.saveToPackedFile(output, monitor);
        println("STAGED-EXPORT " + output);
      }
      default -> throw new IllegalArgumentException("Unknown mode " + mode);
    }
  }
}
