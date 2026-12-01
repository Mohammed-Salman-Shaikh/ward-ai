package dev.ward.application.gate;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.ir.TextFile;
import dev.ward.analysis.domain.port.AnalysisFailedException;
import dev.ward.analysis.domain.rule.CompiledRule;
import dev.ward.analysis.domain.rule.RuleDefinition;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.RuleMatcher;
import dev.ward.analysis.domain.rule.TextCompiledRule;
import dev.ward.analysis.domain.rule.check.SecretScanCheck;
import java.util.List;

/**
 * A rule matcher double: the compiled text rule {@code ruleId} goes over its work budget on the
 * file {@code path}, and every other rule and file behaves as in {@code delegate}.
 */
final class OverBudgetOnFile implements RuleMatcher {
  private final RuleMatcher delegate;
  private final String ruleId;
  private final String path;

  OverBudgetOnFile(final RuleMatcher delegate, final String ruleId, final String path) {
    this.delegate = delegate;
    this.ruleId = ruleId;
    this.path = path;
  }

  @Override
  public CompiledRule compile(final RuleDefinition definition) {
    final CompiledRule real = delegate.compile(definition);
    if (ruleId.equals(definition.id()) && real instanceof TextCompiledRule text) {
      return new Slow(text, path);
    }
    return real;
  }

  /** The text rule that fails on one path. */
  private record Slow(TextCompiledRule real, String path) implements TextCompiledRule {
    @Override
    public RuleDefinition definition() {
      return real.definition();
    }

    @Override
    public List<RuleMatch> matches(final SyntaxNode root) {
      return real.matches(root);
    }

    @Override
    public List<RuleMatch> textMatches(final TextFile file) {
      if (path.equals(file.path())) {
        throw new AnalysisFailedException(SecretScanCheck.OVER_BUDGET);
      }
      return real.textMatches(file);
    }
  }
}
