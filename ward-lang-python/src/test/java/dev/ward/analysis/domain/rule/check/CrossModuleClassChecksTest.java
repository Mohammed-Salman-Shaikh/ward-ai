package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.DependencyEdge;
import dev.ward.analysis.domain.ir.FileSummary;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.python.PythonDependencyResolver;
import dev.ward.analysis.domain.python.PythonFileSummarizer;
import dev.ward.analysis.domain.python.PythonProjectLayout;
import dev.ward.analysis.domain.python.PythonScopes;
import dev.ward.analysis.domain.rule.DependencyView;
import dev.ward.analysis.domain.rule.FlowView;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.ScopeView;
import dev.ward.analysis.domain.scope.NoScopes;
import dev.ward.analysis.domain.scope.UnitScopes;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The class checks that read a base class of another module through the engine's scope view. */
final class CrossModuleClassChecksTest {
  private static final String BASE = "src/base.py";
  private static final String CHILD = "src/child.py";
  private static final String MESSAGE = "message";
  private static final String BASE_RUN = "class Base:\n    def run(self, a, b):\n        pass\n";
  private static final String IMPORT = "from base import Base\n";

  private static SourceUnit unit(final String path, final String source) {
    return new SourceUnit(path, AnalysisLanguage.PYTHON, source);
  }

  private static SyntaxNode tree(final SourceUnit unit) {
    return new AntlrLanguageFrontend().parse(unit).tree();
  }

  /** Runs {@code check} over {@link #CHILD} with the view the engine builds from every file. */
  private static List<RuleMatch> run(final RuleCheck check, final Map<String, String> files) {
    final PythonFileSummarizer summarizer = new PythonFileSummarizer();
    final List<FileSummary> summaries =
        files.entrySet().stream()
            .map(file -> unit(file.getKey(), file.getValue()))
            .map(unit -> summarizer.summarize(unit, tree(unit)))
            .toList();
    final List<DependencyEdge> edges =
        new PythonDependencyResolver(new PythonProjectLayout(List.of("src/")))
            .resolve(summaries)
            .stream()
            .filter(edge -> edge.from().equals(CHILD))
            .toList();
    final List<FileSummary> dependencies =
        summaries.stream()
            .filter(summary -> edges.stream().anyMatch(edge -> edge.to().equals(summary.path())))
            .toList();
    final SourceUnit child = unit(CHILD, files.get(CHILD));
    final SyntaxNode root = tree(child);
    final UnitScopes scopes = new PythonScopes(names -> Set.of()).analyze(child, root);
    final ScopeView view =
        ScopeView.of(scopes, new DependencyView(dependencies, List.of(), edges), NoScopes.INSTANCE);
    return check.matches(root, FlowView.NONE, view, child);
  }

  private static Map<String, String> files(final String base, final String child) {
    final Map<String, String> files = new LinkedHashMap<>();
    files.put(BASE, base);
    files.put(CHILD, child);
    return files;
  }

  private static SignatureOverrideCheck differs() {
    return new SignatureOverrideCheck(SignatureOverrideCheck.Problem.DIFFERS, MESSAGE);
  }

  private static PythonDocstringCheck missingFunction() {
    return new PythonDocstringCheck(PythonDocstringCheck.Problem.MISSING_FUNCTION, MESSAGE);
  }

  @Test
  void overrideWithDifferentSignatureOfBaseInAnotherModuleIsReported() {
    final String child = IMPORT + "class Child(Base):\n    def run(self, a):\n        pass\n";
    assertThat(run(differs(), files(BASE_RUN, child))).hasSize(1);
  }

  @Test
  void compatibleOverrideOfBaseInAnotherModuleIsNotReported() {
    final String child = IMPORT + "class Child(Base):\n    def run(self, a, b):\n        pass\n";
    assertThat(run(differs(), files(BASE_RUN, child))).isEmpty();
  }

  @Test
  void overrideOfBaseInheritedWithinItsModuleIsReported() {
    final String base =
        "class Root:\n    def run(self, a, b):\n        pass\n\nclass Base(Root):\n    pass\n";
    final String child = IMPORT + "class Child(Base):\n    def run(self):\n        pass\n";
    assertThat(run(differs(), files(base, child))).hasSize(1);
  }

  @Test
  void unresolvedBaseIsNotReported() {
    final String child =
        "from missing import Base\nclass Child(Base):\n    def run(self):\n        pass\n";
    assertThat(run(differs(), files(BASE_RUN, child))).isEmpty();
  }

  @Test
  void baseWithAnUnknownAncestorIsNotReported() {
    final String base =
        "from elsewhere import Root\nclass Base(Root):\n    def run(self, a, b):\n        pass\n";
    final String child = IMPORT + "class Child(Base):\n    def run(self):\n        pass\n";
    assertThat(run(differs(), files(base, child))).isEmpty();
  }

  @Test
  void overrideOfBaseInAnotherModuleNeedsNoDocstring() {
    final String child = IMPORT + "class Child(Base):\n    def run(self, a, b):\n        pass\n";
    assertThat(run(missingFunction(), files(BASE_RUN, child))).isEmpty();
  }

  @Test
  void newMethodOfChildOfBaseInAnotherModuleStillNeedsDocstring() {
    final String child = IMPORT + "class Child(Base):\n    def walk(self):\n        pass\n";
    assertThat(run(missingFunction(), files(BASE_RUN, child))).hasSize(1);
  }
}
