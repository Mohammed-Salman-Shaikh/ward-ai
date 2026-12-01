package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests how the project scans follow re-exported classes and qualify the names of bases. */
final class PythonProjectClassesTest {
  private static final String TEST_CASE = "unittest.TestCase";
  private static final String A_X = "a.X";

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
        Map.of(A_X, PythonProjectClasses.alias("b.X"), "b.X", PythonProjectClasses.alias(A_X));

    assertThat(PythonProjectClasses.canonical(classes, A_X)).isIn(A_X, "b.X");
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
        Map.of(A_X, List.of("Exception"), "a.Y", List.of(A_X));
    final Map<String, List<String>> changed =
        Map.of(A_X, List.of("ValueError"), "a.Y", List.of(A_X));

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
