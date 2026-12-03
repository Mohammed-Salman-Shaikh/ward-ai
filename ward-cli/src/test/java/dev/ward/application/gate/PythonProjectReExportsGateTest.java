package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A function annotated {@code NoReturn} is found through a re-export of a package, however many
 * modules the re-export passes through (#963).
 */
class PythonProjectReExportsGateTest {
  @TempDir Path root;

  private PythonImportsProject project() {
    return new PythonImportsProject(root);
  }

  @Test
  void aFunctionReExportedByThePackageEndsThePath() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "from .outcomes import fail\n");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn(PythonImportsProject.APP, "from pkg import fail", PythonImportsProject.BAD);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aFunctionReExportedByThePackageEndsThePathOfASiblingRelativeImport() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "from .outcomes import fail\n");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn(PythonImportsProject.CALLER, "from . import fail", PythonImportsProject.BAD);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aFunctionReExportedTwiceEndsThePath() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "from .api import fail\n");
    project().write("pkg/api.py", "from .outcomes import fail\n");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn(PythonImportsProject.APP, "from pkg import fail", PythonImportsProject.BAD);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aFunctionReExportedUnderAnAliasEndsThePath() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "from .outcomes import fail as abort_now\n");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn(PythonImportsProject.APP, "from pkg import abort_now", "abort_now(\"bad\")");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aFunctionReExportedInASourceFolderEndsThePath() throws IOException {
    project().write("src/pkg/__init__.py", "from .outcomes import fail\n");
    project().write("src/pkg/outcomes.py", PythonImportsProject.NEVER);
    project().callerIn("src/pkg/a.py", "from pkg import fail", PythonImportsProject.BAD);

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aReExportOfAFunctionThatReturnsStillReports() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "from .outcomes import fail\n");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.RETURNS);
    project().callerIn(PythonImportsProject.APP, "from pkg import fail", PythonImportsProject.BAD);

    assertThat(project().findings()).containsExactly(
        PythonImportsProject.findingOf(PythonImportsProject.APP)
    );
  }

  @Test
  void aNameTheReExportDoesNotProvideStillReports() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "from .outcomes import fail\n");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn(PythonImportsProject.APP, "from pkg import other", "other(\"bad\")");

    assertThat(project().findings()).containsExactly(
        PythonImportsProject.findingOf(PythonImportsProject.APP)
    );
  }

  @Test
  void aChangeOfTheReExportIsSeenAgainByTheCachedRun() throws IOException {
    project().write(PythonImportsProject.PACKAGE, "from .outcomes import fail\n");
    project().write(PythonImportsProject.OUTCOMES, PythonImportsProject.NEVER);
    project().callerIn(PythonImportsProject.APP, "from pkg import fail", PythonImportsProject.BAD);
    assertThat(project().findings()).isEmpty();

    project().write(PythonImportsProject.PACKAGE, "from .other import fail\n");
    project().write("pkg/other.py", PythonImportsProject.RETURNS);
    assertThat(project().findings()).containsExactly(
        PythonImportsProject.findingOf(PythonImportsProject.APP)
    );
  }
}
