package dev.ward.analysis.domain.python;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Which assigned values a fallback branch may give a guarded name and keep it safe. */
class PythonFallbackValuesTest {
  private static final Set<String> NONE = Set.of();

  private static boolean fixed(final String... tokens) {
    return PythonFallbackValues.isFixed(List.of(tokens), NONE);
  }

  @Test
  void literalsAreFixed() {
    assertThat(fixed("\"/\"")).isTrue();
    assertThat(fixed("'home'")).isTrue();
    assertThat(fixed("0")).isTrue();
    assertThat(fixed("f\"{x}\"")).isFalse();
  }

  @Test
  void aDottedNameOfTheProgramIsFixed() {
    assertThat(fixed("settings", ".", "LOGIN_REDIRECT_URL")).isTrue();
    assertThat(fixed("HOME")).isTrue();
  }

  @Test
  void aNameTheBodyBindsOrARequestMemberIsNotFixed() {
    assertThat(PythonFallbackValues.isFixed(List.of("other"), Set.of("other"))).isFalse();
    assertThat(fixed("request", ".", "path")).isFalse();
    assertThat(fixed("self", ".", "GET")).isFalse();
    assertThat(fixed("settings", ".")).isFalse();
    assertThat(fixed("settings", "LOGIN")).isFalse();
  }

  @Test
  void aCallOverLiteralsIsFixed() {
    assertThat(fixed("reverse", "(", "\"home\"", ")")).isTrue();
    assertThat(fixed("reverse", "(", "\"a\"", ",", "kwargs", "=", "1", ")")).isTrue();
  }

  @Test
  void aCallOverANameOrWithoutArgumentsIsNotFixed() {
    assertThat(fixed("reverse", "(", "nxt", ")")).isFalse();
    assertThat(fixed("reverse", "(", ")")).isFalse();
    assertThat(fixed("request", ".", "get", "(", "\"a\"", ")")).isFalse();
    assertThat(fixed("reverse", "(", "\"a\"")).isFalse();
  }
}
