package dev.ward.application.gate;

import static dev.ward.application.gate.PythonExceptionsProject.APP_ERROR;
import static dev.ward.application.gate.PythonExceptionsProject.BOTH;
import static dev.ward.application.gate.PythonExceptionsProject.ERRORS;
import static dev.ward.application.gate.PythonExceptionsProject.HANDLERS;
import static dev.ward.application.gate.PythonExceptionsProject.HIERARCHY;
import static dev.ward.application.gate.PythonExceptionsProject.NOT_FOUND;
import static dev.ward.application.gate.PythonExceptionsProject.PACKAGE;
import static dev.ward.application.gate.PythonExceptionsProject.handler;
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
    project().project(BOTH, NOT_FOUND, APP_ERROR);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeImportedByARelativePathIsAccepted() throws IOException {
    project().project("from .errors import AppError, NotFound", NOT_FOUND, APP_ERROR);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfASupertypeImportedFromAParentPackageIsAccepted() throws IOException {
    project().write(PACKAGE, "");
    project().write("app/sub/__init__.py", "");
    project().write(ERRORS, HIERARCHY);
    project().write(
        "app/sub/handlers.py",
        handler("from ..errors import AppError, NotFound", NOT_FOUND, APP_ERROR)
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
    project().project(BOTH, "(NotFound, AppError)", APP_ERROR);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aSupertypeTwoModulesAboveTheReRaisedTypeIsAccepted() throws IOException {
    project().write(PACKAGE, "");
    project().write("app/base.py", "class AppError(Exception):\n    pass\n");
    project().write(
        ERRORS,
        "from .base import AppError\n\n\nclass NotFound(AppError):\n    pass\n"
    );
    project().write(
        HANDLERS,
        handler(
            "from app.errors import NotFound\nfrom app.base import AppError",
            NOT_FOUND,
            APP_ERROR
        )
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aSupertypeBehindAReExportOfThePackageIsAccepted() throws IOException {
    project().write(PACKAGE, "from .errors import AppError, NotFound\n");
    project().write(ERRORS, HIERARCHY);
    project().write(HANDLERS, handler("from app import AppError, NotFound", NOT_FOUND, APP_ERROR));

    assertThat(project().findings()).isEmpty();
  }
}
