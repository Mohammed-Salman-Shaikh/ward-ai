package dev.ward.analysis.domain.flow.taint;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.BasicBlock;
import dev.ward.analysis.domain.ir.ControlFlowGraph;
import dev.ward.analysis.domain.ir.FlowSite;
import dev.ward.analysis.domain.ir.FlowSiteKind;
import dev.ward.analysis.domain.ir.Span;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SpecLookupTest {
  private static final Span SPAN = new Span(1, 1, 1, 10, 0, 9);
  private static final TaintSpec SPEC =
      new TaintSpec(
          List.of(
              entry(FlowSiteKind.CALL, "getParameter", Optional.empty()),
              entry(FlowSiteKind.CALL, "get*", Optional.empty()),
              entry(FlowSiteKind.PARAMETER, "RequestParam", Optional.empty()),
              new TaintEntry(
                  FlowSiteKind.LITERAL,
                  "x",
                  Optional.empty(),
                  Optional.empty(),
                  List.of(),
                  Optional.of(Pattern.compile("secret")),
                  List.of(),
                  List.of(),
                  List.of()
              )
          ),
          List.of(entry(FlowSiteKind.CALL, "exec", Optional.of("runtime"))),
          List.of(entry(FlowSiteKind.CALL, "escape", Optional.empty())),
          List.of(entry(FlowSiteKind.CALL, "concat", Optional.empty()))
      );

  private static TaintEntry entry(
      final FlowSiteKind kind,
      final String name,
      final Optional<String> qualifier
  ) {
    return new TaintEntry(kind, name, Optional.empty(), qualifier, List.of());
  }

  private static FlowSite site(
      final FlowSiteKind kind,
      final String name,
      final String qualifier,
      final List<String> annotations
  ) {
    return new FlowSite(kind, name, qualifier, Optional.empty(), annotations, List.of(), SPAN);
  }

  private static List<FlowSite> sites() {
    return List.of(
        site(FlowSiteKind.CALL, "getParameter", "req", List.of()),
        site(FlowSiteKind.CALL, "getName", "", List.of()),
        site(FlowSiteKind.CALL, "exec", "runtime", List.of()),
        site(FlowSiteKind.CALL, "exec", "other", List.of()),
        site(FlowSiteKind.CALL, "escape", "html", List.of()),
        site(FlowSiteKind.CALL, "concat", "a", List.of()),
        site(FlowSiteKind.CALL, "plain", "a", List.of()),
        site(FlowSiteKind.PARAMETER, "p", "", List.of("RequestParam")),
        site(FlowSiteKind.PARAMETER, "p", "", List.of("Other")),
        site(FlowSiteKind.LITERAL, "my secret text", "", List.of()),
        site(FlowSiteKind.LITERAL, "plain text", "", List.of())
    );
  }

  private static ControlFlowGraph graphOf(final FlowSite site) {
    final BasicBlock block = new BasicBlock(0, List.of(), List.of(), List.of(), List.of(site));
    return new ControlFlowGraph(
        "A#m(0)",
        SPAN,
        List.of(block, new BasicBlock(1, List.of(), List.of(), List.of(), List.of())),
        0,
        1
    );
  }

  @Test
  void matchedAgreesWithTheLinearScanForEverySite() {
    final SpecLookup lookup = SpecLookup.of(SPEC);
    for (final FlowSite site : sites()) {
      assertThat(lookup.matched(site)).as(site.name()).isEqualTo(TaintSpans.matched(site, SPEC));
    }
  }

  @Test
  void propagatedAgreesWithTheEntriesOfTheSpecification() {
    final SpecLookup lookup = SpecLookup.of(SPEC);
    for (final FlowSite site : sites()) {
      assertThat(lookup.propagated(site))
          .as(site.name())
          .isEqualTo(SPEC.propagators().stream().anyMatch(entry -> entry.matches(site)));
    }
  }

  @Test
  void aGraphHasASourceAndMayReachASinkExactlyWhenTheLinearScanSaysSo() {
    final SpecLookup lookup = SpecLookup.of(SPEC);
    for (final FlowSite site : sites()) {
      final ControlFlowGraph graph = graphOf(site);
      assertThat(lookup.hasSource(graph))
          .as(site.name())
          .isEqualTo(TaintSpans.hasSource(graph, SPEC));
      assertThat(lookup.mayReachSink(graph))
          .as(site.name())
          .isEqualTo(TaintSpans.mayReachSink(graph, SPEC));
    }
  }

  @Test
  void aParameterSinkMakesEveryGraphReachASink() {
    final TaintSpec spec =
        new TaintSpec(
            List.of(),
            List.of(entry(FlowSiteKind.PARAMETER, "Sink", Optional.empty())),
            List.of(),
            List.of()
        );
    assertThat(SpecLookup.of(spec).mayReachSink(graphOf(sites().get(0)))).isTrue();
  }
}
