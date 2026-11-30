package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.FileSummary;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.Symbol;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.FileSummarizer;
import dev.ward.analysis.domain.rule.check.PythonClassDetails;
import java.util.List;
import java.util.Map;

/**
 * Summarizes a Python file from its syntax tree: its imports, exported names, declared functions
 * and classes, and used names. A declared class also carries the methods it inherits, for the class
 * checks of the files that import it.
 */
public final class PythonFileSummarizer implements FileSummarizer {
  private static final String CLASS = "class";

  @Override
  public FileSummary summarize(final SourceUnit unit, final SyntaxNode tree) {
    final Map<String, String> details = PythonClassDetails.of(tree);
    final List<Symbol> declared =
        PythonTopLevelDefinitions.declared(tree).stream()
            .map(symbol -> withDetail(symbol, details))
            .toList();
    return new FileSummary(
        unit.path(),
        PythonExports.of(tree),
        PythonImportReferences.of(tree),
        declared,
        PythonTopLevelDefinitions.usedNames(tree)
    );
  }

  private static Symbol withDetail(final Symbol symbol, final Map<String, String> details) {
    return CLASS.equals(symbol.kind()) && details.containsKey(symbol.name())
        ? new Symbol(symbol.name(), symbol.span(), symbol.kind(), details.get(symbol.name()))
        : symbol;
  }
}
