package dev.ward.application.gate;

import static dev.ward.application.gate.PythonImportsProject.BASE_CASE;
import static dev.ward.application.gate.PythonImportsProject.BASE_FILE;
import static dev.ward.application.gate.PythonImportsProject.PLAIN_BASE;
import static dev.ward.application.gate.PythonImportsProject.TEST;
import static dev.ward.application.gate.PythonImportsProject.TEST_FINDING;
import static dev.ward.application.gate.PythonImportsProject.TEST_SHAPE;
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
    project().write(BASE_FILE, BASE_CASE);
    project().testCase("from tests.base import Base");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseOfAnotherFileFoundByARelativeImportEndsThePath() throws IOException {
    project().write("tests/__init__.py", "");
    project().write(BASE_FILE, BASE_CASE);
    project().testCase("from .base import Base");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseOfAnotherFileFoundByAModuleAliasEndsThePath() throws IOException {
    project().write(BASE_FILE, BASE_CASE);
    project().write(TEST, "import tests.base as b" + TEST_SHAPE.replace("(Base)", "(b.Base)"));

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseDerivedThroughTwoFilesEndsThePath() throws IOException {
    project().write(BASE_FILE, BASE_CASE);
    project().write(
        "tests/middle.py",
        "from tests.base import Base\n\nclass Middle(Base):\n    pass\n"
    );
    project().write(
        TEST,
        "from tests.middle import Middle" + TEST_SHAPE.replace("(Base)", "(Middle)")
    );

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseReExportedByThePackageEndsThePath() throws IOException {
    project().write("tests/__init__.py", "from .base import Base\n");
    project().write(BASE_FILE, BASE_CASE);
    project().testCase("from tests import Base");

    assertThat(project().findings()).isEmpty();
  }

  @Test
  void aBaseOfAnotherFileThatIsNotATestCaseStillReports() throws IOException {
    project().write(BASE_FILE, PLAIN_BASE);
    project().testCase("from tests.base import Base");

    assertThat(project().findings()).containsExactly(TEST_FINDING);
  }

  @Test
  void aBaseOfAnotherFileThatTheProjectDoesNotHaveStillReports() throws IOException {
    project().testCase("from vendor.base import Base");

    assertThat(project().findings()).containsExactly(TEST_FINDING);
  }

  @Test
  void aChangeOfTheBaseClassIsSeenAgainByTheCachedRun() throws IOException {
    project().write(BASE_FILE, BASE_CASE);
    project().testCase("from tests.base import Base");
    assertThat(project().findings()).isEmpty();

    project().write(BASE_FILE, PLAIN_BASE);
    assertThat(project().findings()).containsExactly(TEST_FINDING);

    project().write(BASE_FILE, BASE_CASE);
    assertThat(project().findings()).isEmpty();
  }
}
