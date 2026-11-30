package dev.ward.analysis.domain.flow.taint;

import static dev.ward.analysis.domain.flow.taint.GuardedGraphs.END;
import static dev.ward.analysis.domain.flow.taint.GuardedGraphs.RESPONSE;
import static dev.ward.analysis.domain.flow.taint.GuardedGraphs.STRINGIFY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.flow.taint.GuardedGraphs.Fixture;
import dev.ward.analysis.domain.ir.FlowSiteKind;
import dev.ward.analysis.domain.ir.Span;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A sink that lets only text carry taint into its argument. */
class GuardedTextCallsTest {
  @Test
  void aCallThatIsNotListedIsCleanWhenTheSinkTakesText() {
    assertThat(clean(List.of("format"))).containsExactly(STRINGIFY.span(), GuardedGraphs.ARGUMENT);
  }

  @Test
  void aListedCallIsNotCleanWhenTheSinkTakesText() {
    assertThat(clean(List.of("stringify"))).isEmpty();
  }

  @Test
  void aSinkWithoutTextCallsKeepsEveryReadOfTheArgument() {
    assertThat(clean(List.of())).isEmpty();
  }

  private static List<Span> clean(final List<String> textCalls) {
    final Fixture fixture = GuardedGraphs.straight(List.of(STRINGIFY, END));
    final TaintEntry sink =
        new TaintEntry(
            FlowSiteKind.CALL,
            "end",
            Optional.empty(),
            Optional.of(RESPONSE),
            List.of(0),
            Optional.empty(),
            List.of(),
            textCalls,
            List.of()
        );
    return GuardedArgument.of(
        new TaintState(fixture.graph(), null, Map.of()),
        fixture.sink(),
        END,
        GuardedGraphs.ARGUMENT,
        sink
    ).clean();
  }
}
