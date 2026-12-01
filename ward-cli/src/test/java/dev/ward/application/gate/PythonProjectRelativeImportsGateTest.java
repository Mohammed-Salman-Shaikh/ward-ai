package dev.ward.application.gate;

import static dev.ward.application.gate.PythonImportsProject.BAD;
import static dev.ward.application.gate.PythonImportsProject.CALLER;
import static dev.ward.application.gate.PythonImportsProject.NEVER;
import static dev.ward.application.gate.PythonImportsProject.OUTCOMES;
import static dev.ward.application.gate.PythonImportsProject.PACKAGE;
import static dev.ward.application.gate.PythonImportsProject.RETURNS;
import static dev.ward.application.gate.PythonImportsProject.findingOf;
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
    project().write(PACKAGE, "");
    project().write(OUTCOMES, NEVER);
    project().callerIn(CALLER, "from .outcomes import fail", BAD);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aRelativeImportOfAModuleEndsThePathOfItsFunction() throws IOException {
    project().write(PACKAGE, "");
    project().write(OUTCOMES, NEVER);
    project().callerIn(CALLER, "from . import outcomes", "outcomes." + BAD);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aRelativeImportThatClimbsToAParentPackageEndsThePath() throws IOException {
    project().write(PACKAGE, "");
    project().write("pkg/sub/__init__.py", "");
    project().write(OUTCOMES, NEVER);
    project().callerIn("pkg/sub/a.py", "from ..outcomes import fail", BAD);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aRelativeImportOfAFunctionThatReturnsStillReports() throws IOException {
    project().write(PACKAGE, "");
    project().write(OUTCOMES, RETURNS);
    project().callerIn(CALLER, "from .outcomes import fail", BAD);

    assertThat(project().findings()).containsExactly(findingOf(CALLER));
  }

  @Test
  void aRelativeImportOfAnotherModuleThanTheNoReturnOneStillReports() throws IOException {
    project().write(PACKAGE, "");
    project().write(OUTCOMES, NEVER);
    project().write("pkg/other.py", RETURNS);
    project().callerIn(CALLER, "from .other import fail", BAD);

    assertThat(project().findings()).containsExactly(findingOf(CALLER));
  }

  @Test
  void aRelativeImportThatClimbsAboveTheProjectStillReports() throws IOException {
    project().write(OUTCOMES, NEVER);
    project().callerIn(CALLER, "from ...outcomes import fail", BAD);

    assertThat(project().findings()).containsExactly(findingOf(CALLER));
  }
}
