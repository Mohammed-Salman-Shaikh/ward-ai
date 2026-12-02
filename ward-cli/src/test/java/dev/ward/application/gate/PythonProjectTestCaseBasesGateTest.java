package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A test case base class declared in another file of the project makes {@code self.fail()} end
 * the path (#963).
 */
class PythonProjectTestCaseBasesGateTest {
  @TempDir Path root;

  private PythonImportsProject project() {
    return new PythonImportsProject(root);
  }

  @Test
  void aTestCaseBaseOfAnotherFileEndsThePathOfSelfFail() throws IOException {
    project().write(PythonImportsProject.BASE_FILE, PythonImportsProject.BASE_CASE);
    project().testCase("from tests.base import Base");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseOfAnotherFileFoundByARelativeImportEndsThePath() throws IOException {
    project().write("tests/__init__.py", "");
    project().write(PythonImportsProject.BASE_FILE, PythonImportsProject.BASE_CASE);
    project().testCase("from .base import Base");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseOfAnotherFileFoundByAModuleAliasEndsThePath() throws IOException {
    project().write(PythonImportsProject.BASE_FILE, PythonImportsProject.BASE_CASE);
    project().write(
        PythonImportsProject.TEST,
        "import tests.base as b" + PythonImportsProject.TEST_SHAPE.replace("(Base)", "(b.Base)")
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseDerivedThroughTwoFilesEndsThePath() throws IOException {
    project().write(PythonImportsProject.BASE_FILE, PythonImportsProject.BASE_CASE);
    project().write(
        "tests/middle.py",
        "from tests.base import Base\n\nclass Middle(Base):\n    pass\n"
    );
    project().write(
        PythonImportsProject.TEST,
        "from tests.middle import Middle" + PythonImportsProject.TEST_SHAPE.replace(
            "(Base)",
            "(Middle)"
        )
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseReExportedByThePackageEndsThePath() throws IOException {
    project().write("tests/__init__.py", "from .base import Base\n");
    project().write(PythonImportsProject.BASE_FILE, PythonImportsProject.BASE_CASE);
    project().testCase("from tests import Base");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aBaseOfAnotherFileThatIsNotATestCaseStillReports() throws IOException {
    project().write(PythonImportsProject.BASE_FILE, PythonImportsProject.PLAIN_BASE);
    project().testCase("from tests.base import Base");

    assertThat(project().findings()).containsExactly(PythonImportsProject.TEST_FINDING);
  }

  @Test
  void aBaseOfAnotherFileThatTheProjectDoesNotHaveStillReports() throws IOException {
    project().testCase("from vendor.base import Base");

    assertThat(project().findings()).containsExactly(PythonImportsProject.TEST_FINDING);
  }

  @Test
  void aChangeOfTheBaseClassIsSeenAgainByTheCachedRun() throws IOException {
    project().write(PythonImportsProject.BASE_FILE, PythonImportsProject.BASE_CASE);
    project().testCase("from tests.base import Base");
    assertThat(project().findings()).isEmpty();

    project().write(PythonImportsProject.BASE_FILE, PythonImportsProject.PLAIN_BASE);
    assertThat(project().findings()).containsExactly(PythonImportsProject.TEST_FINDING);

    project().write(PythonImportsProject.BASE_FILE, PythonImportsProject.BASE_CASE);
    assertThat(project().findings()).isEmpty();
  }
}
