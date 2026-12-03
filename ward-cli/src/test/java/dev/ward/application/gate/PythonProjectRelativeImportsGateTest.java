package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A function annotated {@code NoReturn} is found through a relative import of its module or of a
 * module of a parent package (#963).
 */
class PythonProjectRelativeImportsGateTest {
  @TempDir Path root;

  private PythonImportsProject project() {
    return new PythonImportsProject(root);
  }

  @Test
  void aRelativeImportOfAFunctionOfAnotherModuleEndsThePath() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn(
        PythonImportsProject.CALLER,
        "from .outcomes import fail",
        PythonImportsProject.BAD
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aRelativeImportOfAModuleEndsThePathOfItsFunction() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn(
        PythonImportsProject.CALLER,
        "from . import outcomes",
        "outcomes." + PythonImportsProject.BAD
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aRelativeImportThatClimbsToAParentPackageEndsThePath() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "");
    project().write("pkg/sub/__init__.py", "");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn("pkg/sub/a.py", "from ..outcomes import fail", PythonImportsProject.BAD);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aRelativeImportOfAFunctionThatReturnsStillReports() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.RETURNS);
    project().callerIn(
        PythonImportsProject.CALLER,
        "from .outcomes import fail",
        PythonImportsProject.BAD
    );

    assertThat(project().findings()).containsExactly(
        PythonImportsProject.findingOf(PythonImportsProject.CALLER)
    );
  }

  @Test
  void aRelativeImportOfAnotherModuleThanTheNoReturnOneStillReports() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().write("pkg/other.py", PythonImportsProject.RETURNS);
    project().callerIn(
        PythonImportsProject.CALLER,
        "from .other import fail",
        PythonImportsProject.BAD
    );

    assertThat(project().findings()).containsExactly(
        PythonImportsProject.findingOf(PythonImportsProject.CALLER)
    );
  }

  @Test
  void aRelativeImportThatClimbsAboveTheProjectStillReports() throws IOException {
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn(
        PythonImportsProject.CALLER,
        "from ...outcomes import fail",
        PythonImportsProject.BAD
    );

    assertThat(project().findings()).containsExactly(
        PythonImportsProject.findingOf(PythonImportsProject.CALLER)
    );
  }
}
