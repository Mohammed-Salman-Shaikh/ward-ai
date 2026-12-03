package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.AnalysisFailedException;
import dev.ward.analysis.domain.rule.FlowView;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.ScopeView;
import dev.ward.analysis.domain.scope.NameReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reports a use of the CommonJS globals {@code __dirname} and {@code __filename} in an ES module.
 * Only a name that no scope declares is reported, so a local constant of the same name is not. A
 * CommonJS file (a {@code .cjs} or {@code .cts} file, or a script with no import or export) has the
 * globals and is skipped; the package manifest is not read, so a {@code .js} file without an import
 * or export counts as a script.
 */
public final class NodeGlobalDirnameFilenameCheck implements RuleCheck {
  private static final Set<String> GLOBALS = Set.of("__dirname", "__filename");
  private static final Set<String> MODULE_ITEMS = Set.of("importStatement", "exportStatement");
  private static final String SOURCE_ELEMENT = "sourceElement";
  private static final String EXPORT = "export";
  private static final Set<String> COMMONJS_EXTENSIONS = Set.of(".cjs", ".cts");
  private static final Set<String> MODULE_EXTENSIONS = Set.of(".mjs", ".mts");

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public NodeGlobalDirnameFilenameCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    throw new AnalysisFailedException("the dirname check needs the scopes");
  }

  @Override
  public List<RuleMatch> matches(
      final SyntaxNode root,
      final FlowView flow,
      final ScopeView view,
      final SourceUnit unit
  ) {
    if (!isEsModule(root, unit.path())) {
      return List.of();
    }
    final List<RuleMatch> matches = new ArrayList<>();
    for (final NameReference reference : view.scopes().references()) {
      if (reference.resolved().isEmpty() && GLOBALS.contains(reference.name())) {
        matches.add(new RuleMatch(reference.span(), message));
      }
    }
    return List.copyOf(matches);
  }

  private static boolean isEsModule(final SyntaxNode root, final String path) {
    if (COMMONJS_EXTENSIONS.stream().anyMatch(path::endsWith)) {
      return false;
    }
    return MODULE_EXTENSIONS.stream().anyMatch(path::endsWith) || declaresModuleItem(root);
  }

  private static boolean declaresModuleItem(final SyntaxNode node) {
    return MODULE_ITEMS.contains(node.kind())
        || SOURCE_ELEMENT.equals(node.kind())
        && !node.children().isEmpty()
        && EXPORT.equals(LeafText.of(node.children().get(0)))
        || node.children().stream().anyMatch(NodeGlobalDirnameFilenameCheck::declaresModuleItem);
  }
}
