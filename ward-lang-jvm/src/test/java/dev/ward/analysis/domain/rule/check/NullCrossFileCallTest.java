package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.types.CallTarget;
import dev.ward.analysis.domain.types.SpanFacts;
import dev.ward.analysis.domain.types.TypeRef;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@code pass-nullable} reads the callee of another file from the resolved call target. */
class NullCrossFileCallTest {
  private static final String MARKED = "org.jspecify.annotations.NullMarked";
  private static final String UNMARKED = "org.jspecify.annotations.NullUnmarked";
  private static final String NULLABLE = "org.jspecify.annotations.Nullable";
  private static final String SOURCE =
      "class Caller {\n  void run() {\n    Helpers.send(\"/x\", null);\n  }\n}\n";
  private static final String CALL = "Helpers.send(\"/x\",null)";

  @Test
  void aNullPassedToANonNullParameterOfAMarkedClassIsReported() {
    assertThat(run(List.of(MARKED), List.of(), List.of())).containsExactly("3:24");
  }

  @Test
  void aNullableParameterIsNotReported() {
    assertThat(run(List.of(MARKED), List.of(), List.of(NULLABLE))).isEmpty();
  }

  @Test
  void aCalleeWithoutNullnessInformationIsNotReported() {
    assertThat(run(List.of(), List.of(), List.of())).isEmpty();
  }

  @Test
  void aNullUnmarkedCalleeIsNotReported() {
    assertThat(run(List.of(MARKED, UNMARKED), List.of(), List.of())).isEmpty();
  }

  private static List<String> run(
      final List<String> declaring,
      final List<String> unused,
      final List<String> second
  ) {
    final CallTarget target =
        new CallTarget(
            TypeRef.of("app.Helpers"),
            "send",
            Collections.nCopies(2, ParsedFacts.OBJECT),
            null,
            true,
            false,
            List.of(),
            List.of(List.of(), second),
            declaring,
            List.of(),
            List.of(),
            List.of(),
            null,
            Map.of(),
            Map.of(),
            null
        );
    final SpanFacts facts = new SpanFacts(
        null,
        null,
        target,
        unused,
        List.of(),
        List.of(),
        List.of(),
        null,
        null
    );
    return new ParsedFacts(SOURCE)
        .at("expression", CALL, facts)
        .run(NullnessCheck.of("pass-nullable", "{value}"));
  }
}
