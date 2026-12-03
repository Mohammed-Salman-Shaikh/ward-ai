package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Language;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A function that another module of the project annotates {@code NoReturn} ends the path of its
 * callers (#963), and a change of that module is seen again by the cached run.
 */
class PythonProjectNoReturnGateTest {
  private static final String RULE = "ward:python/possibly-used-before-assignment";
  private static final String PACKAGE = "pkg/__init__.py";
  private static final String OUTCOMES = "pkg/outcomes.py";
  private static final String CALLER = "pkg/a.py";
  private static final String NEVER =
      "from typing import NoReturn\n\ndef fail(msg: str) -> NoReturn:\n    raise RuntimeError(msg)\n";
  private static final String RETURNS =
      "def fail(msg: str) -> int:\n    return len(msg)\n";
  private static final String CALLS_AFTER_IMPORT =
      "from pkg.outcomes import fail\n\n"
          + "def f(kind: int) -> int:\n"
          + "    if kind == 1:\n"
          + "        value = 1\n"
          + "    else:\n"
          + "        fail(\"bad\")\n"
          + "    return value\n";
  private static final String CALLER_FINDING = CALLER + ":8";

  @TempDir Path root;

  private NoReturnHarness harness() {
    return new NoReturnHarness(root, RULE, Language.PYTHON, BuildTool.UV);
  }

  private void project(final String outcomes, final String caller) throws IOException {
    harness().write(PACKAGE, "");
    harness().write(OUTCOMES, outcomes);
    harness().write(CALLER, caller);
  }

  @Test
  void aNoReturnFunctionImportedFromAnotherModuleEndsThePath() throws IOException {
    project(NEVER, CALLS_AFTER_IMPORT);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aNoReturnFunctionImportedInsideAFunctionEndsThePath() throws IOException {
    project(
        NEVER,
        "def f(kind: int) -> int:\n"
            + "    from pkg.outcomes import fail\n"
            + "    if kind == 1:\n"
            + "        value = 1\n"
            + "    else:\n"
            + "        fail(\"bad\")\n"
            + "    return value\n"
    );

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aNoReturnFunctionCalledThroughAnImportedModuleEndsThePath() throws IOException {
    project(
        NEVER,
        "import pkg.outcomes as outcomes\n\n"
            + "def f(kind: int) -> int:\n"
            + "    if kind == 1:\n"
            + "        value = 1\n"
            + "    else:\n"
            + "        outcomes.fail(\"bad\")\n"
            + "    return value\n"
    );

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aDecoratedNoReturnFunctionEndsThePath() throws IOException {
    project(
        "from typing import NoReturn\n\n"
            + "def mark(function):\n    return function\n\n"
            + "@mark\ndef fail(msg: str) -> NoReturn:\n    raise RuntimeError(msg)\n",
        CALLS_AFTER_IMPORT
    );

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aModuleInASourceFolderIsFoundByItsPackageName() throws IOException {
    harness().write("src/pkg/__init__.py", "");
    harness().write("src/pkg/outcomes.py", NEVER);
    harness().write("src/pkg/a.py", CALLS_AFTER_IMPORT);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aFunctionOfTheSameNameThatReturnsStillReports() throws IOException {
    project(RETURNS, CALLS_AFTER_IMPORT);

    assertThat(harness().findings()).containsExactly(CALLER_FINDING);
  }

  @Test
  void aFunctionOfAnotherModuleThatReturnsStillReports() throws IOException {
    project(NEVER, CALLS_AFTER_IMPORT.replace("pkg.outcomes", "pkg.other"));
    harness().write("pkg/other.py", RETURNS);

    assertThat(harness().findings()).containsExactly(CALLER_FINDING);
  }

  @Test
  void aChangeOfTheHelperIsSeenAgainByTheCachedRun() throws IOException {
    project(NEVER, CALLS_AFTER_IMPORT);
    assertThat(harness().findings()).isEmpty();

    harness().write(OUTCOMES, RETURNS);
    assertThat(harness().findings()).containsExactly(CALLER_FINDING);

    harness().write(OUTCOMES, NEVER);
    assertThat(harness().findings()).isEmpty();
  }
}
