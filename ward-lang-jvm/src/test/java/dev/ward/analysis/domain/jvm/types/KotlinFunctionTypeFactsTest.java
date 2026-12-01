package dev.ward.analysis.domain.jvm.types;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KotlinFunctionTypeFactsTest {
  private static final String SOURCE =
      "package app\nclass K {\n"
          + "  fun f(callback: () -> String, handler: String.(Int) -> Unit, name: String) {\n"
          + "    val a = callback\n    val b = handler\n    val c = name\n  }\n}\n";

  @Test
  void aFunctionTypeIsNotItsReturnType() {
    final Probe probe = Probe.kotlin(SOURCE);

    assertThat(probe.type("callback")).isEqualTo("?");
    assertThat(probe.type("handler")).isEqualTo("?");
    assertThat(probe.type("name")).isEqualTo("java.lang.String");
  }
}
