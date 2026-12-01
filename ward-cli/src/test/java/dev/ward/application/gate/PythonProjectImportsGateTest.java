package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Language;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A function annotated {@code NoReturn} is found through a relative import and through a
 * re-export of a package, and a test case base class declared in another file of the project makes
 * {@code self.fail()} end the path (#963).
 */
class PythonProjectImportsGateTest {
  private static final String RULE = "ward:python/possibly-used-before-assignment";
  private static final String OUTCOMES = "pkg/outcomes.py";
  private static final String CALLER = "pkg/a.py";
  private static final String PACKAGE = "pkg/__init__.py";
  private static final String APP = "app.py";
  private static final String TEST = "tests/test_a.py";
  private static final String BASE_FILE = "tests/base.py";
  private static final String BAD = "fail(\"bad\")";
  private static final String NEVER =
      "from typing import NoReturn\n\ndef fail(msg: str) -> NoReturn:\n    raise RuntimeError(msg)\n";
  private static final String RETURNS = "def fail(msg: str) -> int:\n    return len(msg)\n";
  private static final String SHAPE =
      "\n\ndef f(kind: int) -> int:\n"
          + "    if kind == 1:\n"
          + "        value = 1\n"
          + "    else:\n"
          + "        FAIL\n"
          + "    return value\n";
  private static final String BASE_CASE =
      "from unittest import TestCase\n\nclass Base(TestCase):\n    pass\n";
  private static final String PLAIN_BASE = "class Base:\n    pass\n";
  private static final String TEST_SHAPE =
      "\n\nclass T(Base):\n"
          + "    def test(self, kind):\n"
          + "        if kind == 1:\n"
          + "            value = 1\n"
          + "        else:\n"
          + "            self.fail(\"bad\")\n"
          + "        return value\n";
  private static final String TEST_FINDING = TEST + ":9";

  @TempDir Path root;

  private NoReturnHarness harness() {
    return new NoReturnHarness(root, RULE, Language.PYTHON, BuildTool.UV);
  }

  private void write(final String path, final String text) throws IOException {
    harness().write(path, text);
  }

  private void callerIn(final String path, final String imports, final String call)
      throws IOException {
    write(path, imports + SHAPE.replace("FAIL", call));
  }

  private static String findingOf(final String path) {
    return path + ":8";
  }

  private void testCase(final String imports) throws IOException {
    write(TEST, imports + TEST_SHAPE);
  }

  @Test
  void aRelativeImportOfAFunctionOfAnotherModuleEndsThePath() throws IOException {
    write(PACKAGE, "");
    write(OUTCOMES, NEVER);
    callerIn(CALLER, "from .outcomes import fail", BAD);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aRelativeImportOfAModuleEndsThePathOfItsFunction() throws IOException {
    write(PACKAGE, "");
    write(OUTCOMES, NEVER);
    callerIn(CALLER, "from . import outcomes", "outcomes." + BAD);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aRelativeImportThatClimbsToAParentPackageEndsThePath() throws IOException {
    write(PACKAGE, "");
    write("pkg/sub/__init__.py", "");
    write(OUTCOMES, NEVER);
    callerIn("pkg/sub/a.py", "from ..outcomes import fail", BAD);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aRelativeImportOfAFunctionThatReturnsStillReports() throws IOException {
    write(PACKAGE, "");
    write(OUTCOMES, RETURNS);
    callerIn(CALLER, "from .outcomes import fail", BAD);

    assertThat(harness().findings()).containsExactly(findingOf(CALLER));
  }

  @Test
  void aRelativeImportOfAnotherModuleThanTheNoReturnOneStillReports() throws IOException {
    write(PACKAGE, "");
    write(OUTCOMES, NEVER);
    write("pkg/other.py", RETURNS);
    callerIn(CALLER, "from .other import fail", BAD);

    assertThat(harness().findings()).containsExactly(findingOf(CALLER));
  }

  @Test
  void aRelativeImportThatClimbsAboveTheProjectStillReports() throws IOException {
    write(OUTCOMES, NEVER);
    callerIn(CALLER, "from ...outcomes import fail", BAD);

    assertThat(harness().findings()).containsExactly(findingOf(CALLER));
  }

  @Test
  void aFunctionReExportedByThePackageEndsThePath() throws IOException {
    write(PACKAGE, "from .outcomes import fail\n");
    write(OUTCOMES, NEVER);
    callerIn(APP, "from pkg import fail", BAD);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aFunctionReExportedByThePackageEndsThePathOfASiblingRelativeImport() throws IOException {
    write(PACKAGE, "from .outcomes import fail\n");
    write(OUTCOMES, NEVER);
    callerIn(CALLER, "from . import fail", BAD);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aFunctionReExportedTwiceEndsThePath() throws IOException {
    write(PACKAGE, "from .api import fail\n");
    write("pkg/api.py", "from .outcomes import fail\n");
    write(OUTCOMES, NEVER);
    callerIn(APP, "from pkg import fail", BAD);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aFunctionReExportedUnderAnAliasEndsThePath() throws IOException {
    write(PACKAGE, "from .outcomes import fail as abort_now\n");
    write(OUTCOMES, NEVER);
    callerIn(APP, "from pkg import abort_now", "abort_now(\"bad\")");

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aFunctionReExportedInASourceFolderEndsThePath() throws IOException {
    write("src/pkg/__init__.py", "from .outcomes import fail\n");
    write("src/pkg/outcomes.py", NEVER);
    callerIn("src/pkg/a.py", "from pkg import fail", BAD);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aReExportOfAFunctionThatReturnsStillReports() throws IOException {
    write(PACKAGE, "from .outcomes import fail\n");
    write(OUTCOMES, RETURNS);
    callerIn(APP, "from pkg import fail", BAD);

    assertThat(harness().findings()).containsExactly(findingOf(APP));
  }

  @Test
  void aNameTheReExportDoesNotProvideStillReports() throws IOException {
    write(PACKAGE, "from .outcomes import fail\n");
    write(OUTCOMES, NEVER);
    callerIn(APP, "from pkg import other", "other(\"bad\")");

    assertThat(harness().findings()).containsExactly(findingOf(APP));
  }

  @Test
  void aChangeOfTheReExportIsSeenAgainByTheCachedRun() throws IOException {
    write(PACKAGE, "from .outcomes import fail\n");
    write(OUTCOMES, NEVER);
    callerIn(APP, "from pkg import fail", BAD);
    assertThat(harness().findings()).isEmpty();

    write(PACKAGE, "from .other import fail\n");
    write("pkg/other.py", RETURNS);
    assertThat(harness().findings()).containsExactly(findingOf(APP));
  }

  @Test
  void aTestCaseBaseOfAnotherFileEndsThePathOfSelfFail() throws IOException {
    write(BASE_FILE, BASE_CASE);
    testCase("from tests.base import Base");

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseOfAnotherFileFoundByARelativeImportEndsThePath() throws IOException {
    write("tests/__init__.py", "");
    write(BASE_FILE, BASE_CASE);
    testCase("from .base import Base");

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseOfAnotherFileFoundByAModuleAliasEndsThePath() throws IOException {
    write(BASE_FILE, BASE_CASE);
    write(TEST, "import tests.base as b" + TEST_SHAPE.replace("(Base)", "(b.Base)"));

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseDerivedThroughTwoFilesEndsThePath() throws IOException {
    write(BASE_FILE, BASE_CASE);
    write("tests/middle.py", "from tests.base import Base\n\nclass Middle(Base):\n    pass\n");
    write(TEST, "from tests.middle import Middle" + TEST_SHAPE.replace("(Base)", "(Middle)"));

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aTestCaseBaseReExportedByThePackageEndsThePath() throws IOException {
    write("tests/__init__.py", "from .base import Base\n");
    write(BASE_FILE, BASE_CASE);
    testCase("from tests import Base");

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aBaseOfAnotherFileThatIsNotATestCaseStillReports() throws IOException {
    write(BASE_FILE, PLAIN_BASE);
    testCase("from tests.base import Base");

    assertThat(harness().findings()).containsExactly(TEST_FINDING);
  }

  @Test
  void aBaseOfAnotherFileThatTheProjectDoesNotHaveStillReports() throws IOException {
    testCase("from vendor.base import Base");

    assertThat(harness().findings()).containsExactly(TEST_FINDING);
  }

  @Test
  void aChangeOfTheBaseClassIsSeenAgainByTheCachedRun() throws IOException {
    write(BASE_FILE, BASE_CASE);
    testCase("from tests.base import Base");
    assertThat(harness().findings()).isEmpty();

    write(BASE_FILE, PLAIN_BASE);
    assertThat(harness().findings()).containsExactly(TEST_FINDING);

    write(BASE_FILE, BASE_CASE);
    assertThat(harness().findings()).isEmpty();
  }
}
