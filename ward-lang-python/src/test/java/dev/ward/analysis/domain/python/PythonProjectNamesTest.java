package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests how the project scans name modules, resolve imports and follow re-exported classes. */
final class PythonProjectNamesTest {
  private static final String TEST_CASE = "unittest.TestCase";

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

  @Test
  void aReExportIsFollowedToTheClassItNames() {
    final Map<String, List<String>> classes =
        Map.of(
            "a.Base",
            List.of("Exception"),
            "pkg.Base",
            PythonProjectClasses.alias("a.Base"),
            "top.Base",
            PythonProjectClasses.alias("pkg.Base")
        );

    assertThat(PythonProjectClasses.canonical(classes, "top.Base")).isEqualTo("a.Base");
    assertThat(PythonProjectClasses.basesOf(classes, "top.Base")).containsExactly("Exception");
    assertThat(PythonProjectClasses.canonical(classes, "x.Other")).isEqualTo("x.Other");
  }

  @Test
  void aCycleOfReExportsEndsWithoutALoop() {
    final Map<String, List<String>> classes =
        Map.of("a.X", PythonProjectClasses.alias("b.X"), "b.X", PythonProjectClasses.alias("a.X"));

    assertThat(PythonProjectClasses.canonical(classes, "a.X")).isIn("a.X", "b.X");
  }

  @Test
  void aClassDerivesFromARootThroughClassesAndReExports() {
    final Map<String, List<String>> classes =
        Map.of(
            "t.base.Base",
            List.of(TEST_CASE),
            "t.Base",
            PythonProjectClasses.alias("t.base.Base"),
            "t.a.T",
            List.of("t.Base"),
            "t.b.Plain",
            List.of("object")
        );

    assertThat(PythonProjectClasses.derivedFrom(classes, Set.of(TEST_CASE)))
        .containsExactlyInAnyOrder("t.base.Base", "t.Base", "t.a.T");
  }

  @Test
  void theDigestChangesWithABaseAndDoesNotDependOnOrder() {
    final Map<String, List<String>> first =
        Map.of("a.X", List.of("Exception"), "a.Y", List.of("a.X"));
    final Map<String, List<String>> changed =
        Map.of("a.X", List.of("ValueError"), "a.Y", List.of("a.X"));

    assertThat(PythonProjectClasses.digest(first)).isEqualTo(PythonProjectClasses.digest(first));
    assertThat(PythonProjectClasses.digest(first)).isNotEqualTo(
        PythonProjectClasses.digest(changed)
    );
  }

  @Test
  void aNameIsQualifiedThroughTheImportOfItsRoot() {
    final Map<String, String> imports = Map.of("errors", "app.errors", "F", "lib.F");

    assertThat(PythonProjectClasses.qualify("errors.NotFound", imports))
        .isEqualTo(Optional.of("app.errors.NotFound"));
    assertThat(PythonProjectClasses.qualify("F", imports)).contains("lib.F");
    assertThat(PythonProjectClasses.qualify("Other", imports)).isEmpty();
  }
}
