package dev.ward.analysis.domain.rule.check;

import static dev.ward.analysis.domain.rule.check.CrossModuleClassChecksTest.BASE_RUN;
import static dev.ward.analysis.domain.rule.check.CrossModuleClassChecksTest.IMPORT;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The docstring check reads a base class of another module through the engine's scope view. */
final class CrossModuleDocstringTest {
  private static final String MESSAGE = "message";

  private static PythonDocstringCheck missingFunction() {
    return new PythonDocstringCheck(PythonDocstringCheck.Problem.MISSING_FUNCTION, MESSAGE);
  }

  @Test
  void overrideOfBaseInAnotherModuleNeedsNoDocstring() {
    final String child = IMPORT + "class Child(Base):\n    def run(self, a, b):\n        pass\n";
    assertThat(
        CrossModuleClassChecksTest.run(
            missingFunction(),
            CrossModuleClassChecksTest.files(BASE_RUN, child)
        )
    ).isEmpty();
  }

  @Test
  void newMethodOfChildOfBaseInAnotherModuleStillNeedsDocstring() {
    final String child = IMPORT + "class Child(Base):\n    def walk(self):\n        pass\n";
    assertThat(
        CrossModuleClassChecksTest.run(
            missingFunction(),
            CrossModuleClassChecksTest.files(BASE_RUN, child)
        )
    ).hasSize(1);
  }
}
