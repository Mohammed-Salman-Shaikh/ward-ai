package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Language;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A re-raise ahead of a handler of a supertype is accepted when the exception classes are declared
 * in other modules of the project, however they are imported (#962).
 */
class PythonProjectExceptionsGateTest {
  private static final String RULE = "ward:python/try-except-raise";
  private static final String PACKAGE = "app/__init__.py";
  private static final String ERRORS = "app/errors.py";
  private static final String HANDLERS = "app/handlers.py";
  private static final String BOTH = "from app.errors import AppError, NotFound";
  private static final String NOT_FOUND = "NotFound";
  private static final String APP_ERROR = "AppError";
  private static final String HIERARCHY =
      "class AppError(Exception):\n    pass\n\n\n"
          + "class NotFound(AppError):\n    pass\n\n\n"
          + "class Unrelated(Exception):\n    pass\n";
  private static final String BODY =
      "\n\ndef run(work):\n"
          + "    try:\n"
          + "        work()\n"
          + "    except FIRST:\n"
          + "        raise\n"
          + "    except SECOND:\n"
          + "        pass\n";
  private static final int LINES_BEFORE_HANDLER = 5;

  @TempDir Path root;

  private NoReturnHarness harness() {
    return new NoReturnHarness(root, RULE, Language.PYTHON, BuildTool.UV);
  }

  private void write(final String path, final String text) throws IOException {
    harness().write(path, text);
  }

  private static String handler(final String imports, final String first, final String second) {
    return imports + BODY.replace("FIRST", first).replace("SECOND", second);
  }

  private static String findingOf(final String path, final String imports) {
    return path + ":" + (imports.split("\n").length + LINES_BEFORE_HANDLER);
  }

  private void project(final String imports, final String first, final String second)
      throws IOException {
    write(PACKAGE, "");
    write(ERRORS, HIERARCHY);
    write(HANDLERS, handler(imports, first, second));
  }

  @Test
  void aReRaiseAheadOfASupertypeImportedByAnAbsolutePathIsAccepted() throws IOException {
    project(BOTH, NOT_FOUND, APP_ERROR);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeImportedByARelativePathIsAccepted() throws IOException {
    project("from .errors import AppError, NotFound", NOT_FOUND, APP_ERROR);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeImportedFromAParentPackageIsAccepted() throws IOException {
    write(PACKAGE, "");
    write("app/sub/__init__.py", "");
    write(ERRORS, HIERARCHY);
    write(
        "app/sub/handlers.py",
        handler("from ..errors import AppError, NotFound", NOT_FOUND, APP_ERROR)
    );

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeReachedThroughAModuleIsAccepted() throws IOException {
    project("from . import errors", "errors.NotFound", "errors.AppError");

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeReachedThroughAModuleAliasIsAccepted() throws IOException {
    project("import app.errors as errs", "errs.NotFound", "errs.AppError");

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aReRaiseOfATupleOfProjectTypesAheadOfTheirSupertypeIsAccepted() throws IOException {
    project(BOTH, "(NotFound, AppError)", APP_ERROR);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aSupertypeTwoModulesAboveTheReRaisedTypeIsAccepted() throws IOException {
    write(PACKAGE, "");
    write("app/base.py", "class AppError(Exception):\n    pass\n");
    write(ERRORS, "from .base import AppError\n\n\nclass NotFound(AppError):\n    pass\n");
    write(
        HANDLERS,
        handler(
            "from app.errors import NotFound\nfrom app.base import AppError",
            NOT_FOUND,
            APP_ERROR
        )
    );

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aSupertypeBehindAReExportOfThePackageIsAccepted() throws IOException {
    write(PACKAGE, "from .errors import AppError, NotFound\n");
    write(ERRORS, HIERARCHY);
    write(HANDLERS, handler("from app import AppError, NotFound", NOT_FOUND, APP_ERROR));

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aProjectTypeAheadOfTheBuiltInExceptionIsAccepted() throws IOException {
    project("from app.errors import NotFound", NOT_FOUND, "Exception");

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfAnUnrelatedImportedClassStillReports() throws IOException {
    final String imports = "from app.errors import AppError, Unrelated";
    project(imports, "Unrelated", APP_ERROR);

    assertThat(harness().findings()).containsExactly(findingOf(HANDLERS, imports));
  }

  @Test
  void aReRaiseAheadOfASubtypeStillReports() throws IOException {
    project(BOTH, APP_ERROR, NOT_FOUND);

    assertThat(harness().findings()).containsExactly(findingOf(HANDLERS, BOTH));
  }

  @Test
  void aReRaiseAsTheLastHandlerStillReports() throws IOException {
    final String imports = "from app.errors import NotFound";
    project(imports, NOT_FOUND, "ValueError");

    assertThat(harness().findings()).containsExactly(findingOf(HANDLERS, imports));
  }

  @Test
  void aTypeOfAModuleTheProjectDoesNotHaveStillReportsBeforeAProjectSupertype()
      throws IOException {
    final String imports = "from vendor.errors import NotFound\nfrom app.errors import AppError";
    project(imports, NOT_FOUND, APP_ERROR);

    assertThat(harness().findings()).containsExactly(findingOf(HANDLERS, imports));
  }

  @Test
  void aSameNamedClassOfAnotherModuleDoesNotInheritTheSupertype() throws IOException {
    final String imports = "from app.other import NotFound\nfrom app.errors import AppError";
    write("app/other.py", "class NotFound(Exception):\n    pass\n");
    project(imports, NOT_FOUND, APP_ERROR);

    assertThat(harness().findings()).containsExactly(findingOf(HANDLERS, imports));
  }

  @Test
  void aChangeOfTheHierarchyIsSeenAgainByTheCachedRun() throws IOException {
    project(BOTH, NOT_FOUND, APP_ERROR);
    assertThat(harness().findings()).isEmpty();

    write(ERRORS, HIERARCHY.replace("NotFound(AppError)", "NotFound(Exception)"));
    assertThat(harness().findings()).containsExactly(findingOf(HANDLERS, BOTH));

    write(ERRORS, HIERARCHY);
    assertThat(harness().findings()).isEmpty();
  }
}
