package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests how the project scans name modules and resolve imports. */
final class PythonProjectNamesTest {
  private static SyntaxNode tree(final String source) {
    return new AntlrLanguageFrontend()
        .parse(new SourceUnit("m.py", AnalysisLanguage.PYTHON, source))
        .tree();
  }

  @Test
  void aRelativeModuleIsResolvedAgainstTheDirectoryOfTheFile() {
    assertThat(PythonRelativeModules.absolute(".x", "a/b/c.py")).contains("a.b.x");
    assertThat(PythonRelativeModules.absolute("..x", "a/b/c.py")).contains("a.x");
    assertThat(PythonRelativeModules.absolute(".", "a/b/c.py")).contains("a.b");
    assertThat(PythonRelativeModules.absolute("..", "a/b/c.py")).contains("a");
    assertThat(PythonRelativeModules.absolute("..x", "a/c.py")).contains("x");
    assertThat(PythonRelativeModules.absolute(".x", "c.py")).contains("x");
  }

  @Test
  void aRelativeModuleAboveTheProjectRootHasNoName() {
    assertThat(PythonRelativeModules.absolute("...x", "a/c.py")).isEmpty();
    assertThat(PythonRelativeModules.absolute("..x", "c.py")).isEmpty();
  }

  @Test
  void anAbsoluteModuleIsKept() {
    assertThat(PythonRelativeModules.absolute("os.path", "a/c.py")).contains("os.path");
  }

  @Test
  void relativeImportsAreBoundToTheirProjectModuleOnlyWhenThePathIsKnown() {
    final SyntaxNode root =
        tree("from .x import f\nfrom . import g\nfrom ..y import h as k\nimport os\n");

    assertThat(PythonImportAliases.of(root, "a/b/c.py"))
        .containsEntry("f", "a.b.x.f")
        .containsEntry("g", "a.b.g")
        .containsEntry("k", "a.y.h")
        .containsEntry("os", "os");
    assertThat(PythonImportAliases.of(root)).containsOnlyKeys("os");
  }

  @Test
  void aFromImportAtTheRootBindsTheMemberAsTheModule() {
    assertThat(PythonImportAliases.of(tree("from . import g\n"), "c.py")).containsEntry("g", "g");
  }

  @Test
  void aFileIsNamedFromTheRootAndFromItsPackage() {
    final Set<String> paths = Set.of("src/pkg/__init__.py", "src/pkg/a.py");

    assertThat(PythonModuleNames.of("src/pkg/a.py", paths)).containsExactlyInAnyOrder(
        "src.pkg.a",
        "pkg.a"
    );
    assertThat(PythonModuleNames.of("src/pkg/__init__.py", paths)).containsExactlyInAnyOrder(
        "src.pkg",
        "pkg"
    );
  }
}
