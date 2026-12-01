package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.port.ScopeAnalysis;
import dev.ward.analysis.domain.rule.DependencyView;
import dev.ward.analysis.domain.rule.FlowView;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.ScopeView;
import dev.ward.analysis.domain.scope.UnitScopes;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The handler body check reads the exception classes of the project through the scope view. */
final class HandlerBodyProjectTest {
  private static final Map<String, List<String>> PROJECT =
      Map.of(
          "app.errors.AppError",
          List.of("Exception"),
          "app.errors.NotFound",
          List.of("app.errors.AppError"),
          "app.errors.Unrelated",
          List.of("Exception")
      );
  private static final String HANDLER =
      "\n\ndef run(work):\n    try:\n        work()\n    except NotFound:\n        raise\n"
          + "    except AppError:\n        pass\n";

  private static List<RuleMatch> run(final String path, final String source, final boolean known) {
    final SourceUnit unit = new SourceUnit(path, AnalysisLanguage.PYTHON, source);
    final SyntaxNode root = PythonSources.tree(source);
    final ScopeAnalysis analysis =
        new ScopeAnalysis() {
          @Override
          public UnitScopes analyze(final SourceUnit unit, final SyntaxNode tree) {
            return UnitScopes.EMPTY;
          }

          @Override
          public Set<String> builtins(final Set<String> environments) {
            return Set.of();
          }

          @Override
          public Map<String, List<String>> projectClassBases() {
            return known ? PROJECT : Map.of();
          }
        };
    final ScopeView view = ScopeView.of(UnitScopes.EMPTY, DependencyView.NONE, analysis);
    return new HandlerBodyCheck(Pattern.compile("(?s)raise\\b.*"), false, true, "m")
        .matches(root, FlowView.NONE, view, unit);
  }

  @Test
  void anAbsoluteImportOfTheHierarchyIsRead() {
    assertThat(run("app/h.py", "from app.errors import AppError, NotFound" + HANDLER, true))
        .isEmpty();
  }

  @Test
  void aRelativeImportOfTheHierarchyIsRead() {
    assertThat(run("app/h.py", "from .errors import AppError, NotFound" + HANDLER, true))
        .isEmpty();
    assertThat(run("app/sub/h.py", "from ..errors import AppError, NotFound" + HANDLER, true))
        .isEmpty();
  }

  @Test
  void aRelativeImportOfAnotherModuleIsNotTheHierarchy() {
    assertThat(run("app/h.py", "from .other import AppError, NotFound" + HANDLER, true))
        .hasSize(1);
  }

  @Test
  void aRelativeImportThatLeavesTheProjectIsNotTheHierarchy() {
    assertThat(run("app/h.py", "from ...errors import AppError, NotFound" + HANDLER, true))
        .hasSize(1);
  }

  @Test
  void anUnrelatedClassOfTheProjectStillReports() {
    final String source =
        "from app.errors import AppError, Unrelated"
            + HANDLER.replace("NotFound", "Unrelated");
    assertThat(run("app/h.py", source, true)).hasSize(1);
  }

  @Test
  void withoutTheProjectClassesTheHierarchyIsUnknownAndReports() {
    assertThat(run("app/h.py", "from app.errors import AppError, NotFound" + HANDLER, false))
        .hasSize(1);
  }
}
