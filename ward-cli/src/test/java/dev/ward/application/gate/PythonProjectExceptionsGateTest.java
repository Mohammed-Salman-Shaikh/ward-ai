package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A re-raise ahead of a handler of a supertype is accepted when the exception classes are declared
 * in other modules of the project, however they are imported (#962).
 */
class PythonProjectExceptionsGateTest {
  @TempDir Path root;

  private PythonExceptionsProject project() {
    return new PythonExceptionsProject(root);
  }

  @Test
  void aReRaiseAheadOfASupertypeImportedByAnAbsolutePathIsAccepted() throws IOException {
    project().project(
        PythonExceptionsProject.BOTH,
        PythonExceptionsProject.NOT_FOUND,
        PythonExceptionsProject.APP_ERROR
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeImportedByARelativePathIsAccepted() throws IOException {
    project().project(
        "from .errors import AppError, NotFound",
        PythonExceptionsProject.NOT_FOUND,
        PythonExceptionsProject.APP_ERROR
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeImportedFromAParentPackageIsAccepted() throws IOException {
    project().write(PythonExceptionsProject.PACKAGE, "");
    project().write("app/sub/__init__.py", "");
    project().write(PythonExceptionsProject.ERRORS, PythonExceptionsProject.HIERARCHY);
    project().write(
        "app/sub/handlers.py",
        PythonExceptionsProject.handler(
            "from ..errors import AppError, NotFound",
            PythonExceptionsProject.NOT_FOUND,
            PythonExceptionsProject.APP_ERROR
        )
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeReachedThroughAModuleIsAccepted() throws IOException {
    project().project("from . import errors", "errors.NotFound", "errors.AppError");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeReachedThroughAModuleAliasIsAccepted() throws IOException {
    project().project("import app.errors as errs", "errs.NotFound", "errs.AppError");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReRaiseOfATupleOfProjectTypesAheadOfTheirSupertypeIsAccepted() throws IOException {
    project().project(
        PythonExceptionsProject.BOTH,
        "(NotFound, AppError)",
        PythonExceptionsProject.APP_ERROR
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aSupertypeTwoModulesAboveTheReRaisedTypeIsAccepted() throws IOException {
    project().write(PythonExceptionsProject.PACKAGE, "");
    project().write("app/base.py", "class AppError(Exception):\n    pass\n");
    project().write(
        PythonExceptionsProject.ERRORS,
        "from .base import AppError\n\n\nclass NotFound(AppError):\n    pass\n"
    );
    project().write(
        PythonExceptionsProject.HANDLERS,
        PythonExceptionsProject.handler(
            "from app.errors import NotFound\nfrom app.base import AppError",
            PythonExceptionsProject.NOT_FOUND,
            PythonExceptionsProject.APP_ERROR
        )
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aSupertypeBehindAReExportOfThePackageIsAccepted() throws IOException {
    project().write(PythonExceptionsProject.PACKAGE, "from .errors import AppError, NotFound\n");
    project().write(PythonExceptionsProject.ERRORS, PythonExceptionsProject.HIERARCHY);
    project().write(
        PythonExceptionsProject.HANDLERS,
        PythonExceptionsProject.handler(
            "from app import AppError, NotFound",
            PythonExceptionsProject.NOT_FOUND,
            PythonExceptionsProject.APP_ERROR
        )
    );

    assertThat(project().findings()).isEmpty();
  }
}
