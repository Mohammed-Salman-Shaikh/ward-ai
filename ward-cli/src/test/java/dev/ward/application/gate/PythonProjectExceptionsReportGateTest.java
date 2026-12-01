package dev.ward.application.gate;

import static dev.ward.application.gate.PythonExceptionsProject.APP_ERROR;
import static dev.ward.application.gate.PythonExceptionsProject.BOTH;
import static dev.ward.application.gate.PythonExceptionsProject.ERRORS;
import static dev.ward.application.gate.PythonExceptionsProject.HANDLERS;
import static dev.ward.application.gate.PythonExceptionsProject.HIERARCHY;
import static dev.ward.application.gate.PythonExceptionsProject.NOT_FOUND;
import static dev.ward.application.gate.PythonExceptionsProject.findingOf;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A re-raise ahead of a built-in supertype is accepted, one that no handler of a supertype follows
 * is still reported, and a change of the exception classes is seen again by the cached run (#962).
 */
class PythonProjectExceptionsReportGateTest {
  @TempDir Path root;

  private PythonExceptionsProject project() {
    return new PythonExceptionsProject(root);
  }

  @Test
  void aProjectTypeAheadOfTheBuiltInExceptionIsAccepted() throws IOException {
    project().project("from app.errors import NotFound", NOT_FOUND, "Exception");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfAnUnrelatedImportedClassStillReports() throws IOException {
    final String imports = "from app.errors import AppError, Unrelated";
    project().project(imports, "Unrelated", APP_ERROR);

    assertThat(project().findings()).containsExactly(findingOf(HANDLERS, imports));
  }

  @Test
  void aReRaiseAheadOfASubtypeStillReports() throws IOException {
    project().project(BOTH, APP_ERROR, NOT_FOUND);

    assertThat(project().findings()).containsExactly(findingOf(HANDLERS, BOTH));
  }

  @Test
  void aReRaiseAsTheLastHandlerStillReports() throws IOException {
    final String imports = "from app.errors import NotFound";
    project().project(imports, NOT_FOUND, "ValueError");

    assertThat(project().findings()).containsExactly(findingOf(HANDLERS, imports));
  }

  @Test
  void aTypeOfAModuleTheProjectDoesNotHaveStillReportsBeforeAProjectSupertype()
      throws IOException {
    final String imports = "from vendor.errors import NotFound\nfrom app.errors import AppError";
    project().project(imports, NOT_FOUND, APP_ERROR);

    assertThat(project().findings()).containsExactly(findingOf(HANDLERS, imports));
  }

  @Test
  void aSameNamedClassOfAnotherModuleDoesNotInheritTheSupertype() throws IOException {
    final String imports = "from app.other import NotFound\nfrom app.errors import AppError";
    project().write("app/other.py", "class NotFound(Exception):\n    pass\n");
    project().project(imports, NOT_FOUND, APP_ERROR);

    assertThat(project().findings()).containsExactly(findingOf(HANDLERS, imports));
  }

  @Test
  void aChangeOfTheHierarchyIsSeenAgainByTheCachedRun() throws IOException {
    project().project(BOTH, NOT_FOUND, APP_ERROR);
    assertThat(project().findings()).isEmpty();

    project().write(ERRORS, HIERARCHY.replace("NotFound(AppError)", "NotFound(Exception)"));
    assertThat(project().findings()).containsExactly(findingOf(HANDLERS, BOTH));

    project().write(ERRORS, HIERARCHY);
    assertThat(project().findings()).isEmpty();
  }
}
