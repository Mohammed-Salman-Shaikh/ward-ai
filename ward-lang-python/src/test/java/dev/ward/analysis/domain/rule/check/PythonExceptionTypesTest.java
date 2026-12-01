package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests the by-name exception hierarchy behind the handler body check. */
final class PythonExceptionTypesTest {
  private static final String EXCEPTION = "except Exception";
  private static final String KEY_ERROR = "except KeyError";
  private static final String VALUE_ERROR = "except ValueError";
  private static final String KEY_OR_TYPE = "except (KeyError, TypeError)";

  @Test
  void aBuiltInTypeIsCaughtByItsAncestorsOnly() {
    assertThat(caught(KEY_ERROR, "except LookupError")).isTrue();
    assertThat(caught(KEY_ERROR, EXCEPTION)).isTrue();
    assertThat(caught("except ConnectionResetError", "except OSError")).isTrue();
    assertThat(caught(KEY_ERROR, VALUE_ERROR)).isFalse();
    assertThat(caught(EXCEPTION, KEY_ERROR)).isFalse();
  }

  @Test
  void theBaseExceptionChildrenAreCaughtOnlyByBaseExceptionOrABareClause() {
    assertThat(caught("except KeyboardInterrupt", "except BaseException")).isTrue();
    assertThat(caught("except SystemExit", "except")).isTrue();
    assertThat(caught("except KeyboardInterrupt", EXCEPTION)).isFalse();
    assertThat(caught("except GeneratorExit", VALUE_ERROR)).isFalse();
  }

  @Test
  void aliasesAndAsClausesAreRead() {
    assertThat(caught("except IOError", "except OSError as error")).isTrue();
    assertThat(caught("except OSError", "except EnvironmentError")).isTrue();
  }

  @Test
  void everyTypeOfATupleMustBeCaught() {
    assertThat(caught(KEY_OR_TYPE, EXCEPTION)).isTrue();
    assertThat(caught(KEY_OR_TYPE, KEY_ERROR)).isFalse();
    assertThat(caught(KEY_OR_TYPE, KEY_ERROR, "except TypeError")).isTrue();
  }

  @Test
  void anUnknownNameDerivesFromException() {
    assertThat(caught("except CustomError", EXCEPTION)).isTrue();
    assertThat(caught("except CustomError", VALUE_ERROR)).isFalse();
  }

  @Test
  void aBareClauseIsNeverReportedAsCaught() {
    assertThat(caught("except", EXCEPTION)).isFalse();
  }

  private static boolean caught(final String clause, final String... later) {
    return PythonExceptionTypes.caughtByLater(clause, List.of(later));
  }
}
