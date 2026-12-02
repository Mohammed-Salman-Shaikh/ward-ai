package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.python.PythonTokens.Range;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A name is falsy whenever a condition is false only when it is an {@code or} operand of it. */
class PythonFalsyOperandsTest {
  private static boolean implied(final String... tokens) {
    return PythonFalsyOperands.impliedBy(List.of(tokens), new Range(0, tokens.length), "t");
  }

  @Test
  void theNameAloneOrAnOrOperandImpliesIt() {
    assertThat(implied("t")).isTrue();
    assertThat(implied("(", "t", ")")).isTrue();
    assertThat(implied("(", "t", "or", "o", ")")).isTrue();
    assertThat(implied("o", "or", "t")).isTrue();
  }

  @Test
  void anotherNameAnAndOrACallDoesNotImplyIt() {
    assertThat(implied("o")).isFalse();
    assertThat(implied("(", "t", "and", "o", ")")).isFalse();
    assertThat(implied("(", "o", "or", "o", ")")).isFalse();
    assertThat(implied("t", "(", ")")).isFalse();
  }
}
