package dev.ward.application.gate;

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
    project().project(
        "from app.errors import NotFound",
        PythonExceptionsProject.NOT_FOUND,
        "Exception"
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReRaiseAheadOfAnUnrelatedImportedClassStillReports() throws IOException {
    final String imports = "from app.errors import AppError, Unrelated";
    project().project(imports, "Unrelated", PythonExceptionsProject.APP_ERROR);

    assertThat(project().findings()).containsExactly(
        PythonExceptionsProject.findingOf(PythonExceptionsProject.HANDLERS, imports)
    );
  }

  @Test
  void aReRaiseAheadOfASubtypeStillReports() throws IOException {
    project().project(
        PythonExceptionsProject.BOTH,
        PythonExceptionsProject.APP_ERROR,
        PythonExceptionsProject.NOT_FOUND
    );

    assertThat(project().findings()).containsExactly(
        PythonExceptionsProject.findingOf(
            PythonExceptionsProject.HANDLERS,
            PythonExceptionsProject.BOTH
        )
    );
  }

  @Test
  void aReRaiseAsTheLastHandlerStillReports() throws IOException {
    final String imports = "from app.errors import NotFound";
    project().project(imports, PythonExceptionsProject.NOT_FOUND, "ValueError");

    assertThat(project().findings()).containsExactly(
        PythonExceptionsProject.findingOf(PythonExceptionsProject.HANDLERS, imports)
    );
  }

  @Test
  void aTypeOfAModuleTheProjectDoesNotHaveStillReportsBeforeAProjectSupertype()
      throws IOException {
    final String imports = "from vendor.errors import NotFound\nfrom app.errors import AppError";
    project().project(
        imports,
        PythonExceptionsProject.NOT_FOUND,
        PythonExceptionsProject.APP_ERROR
    );

    assertThat(project().findings()).containsExactly(
        PythonExceptionsProject.findingOf(PythonExceptionsProject.HANDLERS, imports)
    );
  }

  @Test
  void aSameNamedClassOfAnotherModuleDoesNotInheritTheSupertype() throws IOException {
    final String imports = "from app.other import NotFound\nfrom app.errors import AppError";
    project().write("app/other.py", "class NotFound(Exception):\n    pass\n");
    project().project(
        imports,
        PythonExceptionsProject.NOT_FOUND,
        PythonExceptionsProject.APP_ERROR
    );

    assertThat(project().findings()).containsExactly(
        PythonExceptionsProject.findingOf(PythonExceptionsProject.HANDLERS, imports)
    );
  }

  @Test
  void aChangeOfTheHierarchyIsSeenAgainByTheCachedRun() throws IOException {
    project().project(
        PythonExceptionsProject.BOTH,
        PythonExceptionsProject.NOT_FOUND,
        PythonExceptionsProject.APP_ERROR
    );
    assertThat(project().findings()).isEmpty();

    project().write(
        PythonExceptionsProject.ERRORS,
        PythonExceptionsProject.HIERARCHY.replace("NotFound(AppError)", "NotFound(Exception)")
    );
    assertThat(project().findings()).containsExactly(
        PythonExceptionsProject.findingOf(
            PythonExceptionsProject.HANDLERS,
            PythonExceptionsProject.BOTH
        )
    );

    project().write(PythonExceptionsProject.ERRORS, PythonExceptionsProject.HIERARCHY);
    assertThat(project().findings()).isEmpty();
  }
}
