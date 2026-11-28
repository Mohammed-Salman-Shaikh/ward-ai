package dev.ward.analysis.domain.jvm.types;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** A class of another file carries the {@code @NullMarked} of its package-info. */
class NativeJvmTypeFactsPackageNullnessTest {
  private static final String CALLER =
      "package app;\npublic class App {\n  void go() {\n    Helpers.send(\"/x\", null);\n  }\n}\n";
  private static final String HELPERS =
      "package app;\npublic class Helpers {\n  static String send(String url, String body) { return url; }\n}\n";
  private static final String MARKED = "org.jspecify.annotations.NullMarked";

  @Test
  void aCalleeInAMarkedPackageIsMarked() {
    final Probe probe =
        new Probe(
            CALLER,
            Map.of(
                "app.Helpers",
                HELPERS,
                "app.package-info",
                "@org.jspecify.annotations.NullMarked\npackage app;\n"
            )
        );

    assertThat(probe.call("Helpers.send(\"/x\", null)").orElseThrow().declaringAnnotations())
        .contains(MARKED);
  }

  @Test
  void aCalleeInAPackageWithoutAScopeIsNotMarked() {
    final Probe probe = new Probe(CALLER, Map.of("app.Helpers", HELPERS));

    assertThat(probe.call("Helpers.send(\"/x\", null)").orElseThrow().declaringAnnotations())
        .doesNotContain(MARKED);
  }
}
