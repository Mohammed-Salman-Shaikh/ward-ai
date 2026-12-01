package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests how an except clause is read through the imports and the classes of the project. */
final class ExceptionScopeTest {
  private static final String APP_ERROR = "app.errors.AppError";
  private static final String NOT_FOUND = "app.errors.NotFound";
  private static final String NOT_FOUND_CLAUSE = "except NotFound";
  private static final Map<String, List<String>> PROJECT =
      Map.of(
          APP_ERROR,
          List.of("Exception"),
          NOT_FOUND,
          List.of(APP_ERROR),
          "app.errors.Unrelated",
          List.of("Exception"),
          "app.AppError",
          List.of("=" + APP_ERROR),
          "app.NotFound",
          List.of("=" + NOT_FOUND)
      );
  private static final Map<String, String> IMPORTS =
      Map.of(
          "AppError",
          APP_ERROR,
          "NotFound",
          NOT_FOUND,
          "Unrelated",
          "app.errors.Unrelated",
          "errors",
          "app.errors"
      );
  private static final SyntaxNode EMPTY = PythonSources.tree("x = 1\n");

  @Test
  void anImportedProjectClassIsCaughtByItsImportedSupertype() {
    assertThat(caught(NOT_FOUND_CLAUSE, "except AppError")).isTrue();
    assertThat(caught("except errors.NotFound", "except errors.AppError")).isTrue();
    assertThat(caught(NOT_FOUND_CLAUSE, "except errors.AppError")).isTrue();
  }

  @Test
  void aProjectClassIsCaughtByTheBuiltInTypesItDerivesFrom() {
    assertThat(caught(NOT_FOUND_CLAUSE, "except Exception")).isTrue();
    assertThat(caught(NOT_FOUND_CLAUSE, "except ValueError")).isFalse();
  }

  @Test
  void anUnrelatedProjectClassIsNotCaughtBySiblingTypes() {
    assertThat(caught("except Unrelated", "except AppError")).isFalse();
    assertThat(caught("except AppError", NOT_FOUND_CLAUSE)).isFalse();
  }

  @Test
  void aReExportIsTheSameClassAsItsDeclaration() {
    final Map<String, String> imports = Map.of("NotFound", "app.NotFound", "AppError", APP_ERROR);
    assertThat(caught(imports, NOT_FOUND_CLAUSE, "except AppError")).isTrue();
    assertThat(
        caught(
            Map.of("NotFound", NOT_FOUND, "Other", "app.NotFound"),
            NOT_FOUND_CLAUSE,
            "except Other"
        )
    )
        .isTrue();
  }

  @Test
  void aClassOfAnotherModuleWithTheSameLastNameIsNotTheProjectClass() {
    final Map<String, String> imports = Map.of(
        "NotFound",
        "vendor.NotFound",
        "AppError",
        APP_ERROR
    );
    assertThat(caught(imports, NOT_FOUND_CLAUSE, "except AppError")).isFalse();
  }

  @Test
  void aNameThatIsNotImportedIsReadByItsLastSegment() {
    assertThat(caught("except json.JSONDecodeError", "except ValueError")).isTrue();
    assertThat(caught(NOT_FOUND_CLAUSE, "except Exception")).isTrue();
    assertThat(caught(Map.of(), NOT_FOUND_CLAUSE, "except AppError")).isFalse();
  }

  @Test
  void aClassOfTheFileThatDerivesFromAProjectClassIsCaughtByItsSupertype() {
    final SyntaxNode root = PythonSources.tree("class Local(NotFound):\n    pass\n");
    final ExceptionScope scope = ExceptionScope.of(root, IMPORTS, PROJECT);
    assertThat(
        PythonExceptionTypes.caughtByLater("except Local", List.of("except AppError"), scope)
    )
        .isTrue();
    assertThat(
        PythonExceptionTypes.caughtByLater("except Local", List.of("except KeyError"), scope)
    )
        .isFalse();
  }

  private static boolean caught(final String clause, final String later) {
    return caught(IMPORTS, clause, later);
  }

  private static boolean caught(
      final Map<String,
      String> imports,
      final String clause,
      final String later
  ) {
    return PythonExceptionTypes.caughtByLater(
        clause,
        List.of(later),
        ExceptionScope.of(EMPTY, imports, PROJECT)
    );
  }
}
