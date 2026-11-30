package dev.ward.analysis.domain.rust;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.BasicBlock;
import dev.ward.analysis.domain.ir.ControlFlowGraph;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RustControlFlowDivergenceTest {
  private static final String NO_PARAMETER = "f(0)";

  @ParameterizedTest
  @ValueSource(
      strings = {
          "panic!(\"x\");",
          "unreachable!();",
          "todo!();",
          "unimplemented!();",
          "std::panic!(\"x\");",
          "std::process::exit(1);",
          "process::abort();",
          "never();"
      }
  )
  void aDivergingCallStatementEndsTheFlow(final String call) {
    final ControlFlowGraph graph =
        RustFlowFixtures.graph(
            "fn never() -> ! { loop {} } fn f() { " + call + " let dead = 2; }",
            NO_PARAMETER
        );

    assertThat(deadReachable(graph)).isFalse();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
          "helper();",
          "println!(\"x\");",
          "assert!(true);",
          "other::exit(1);",
          "if c { panic!(\"x\"); }"
      }
  )
  void aCallThatReturnsKeepsTheFlow(final String call) {
    final ControlFlowGraph graph =
        RustFlowFixtures.graph(
            "fn helper() {} fn f(c: bool) { " + call + " let dead = 2; }",
            "f(1)"
        );

    assertThat(deadReachable(graph)).isTrue();
  }

  @Test
  void aDivergingTailOfAnArmEndsOnlyThatArm() {
    final ControlFlowGraph graph =
        RustFlowFixtures.graph(
            "fn f(c: bool) { match c { true => panic!(\"x\"), false => {} } let dead = 2; }",
            "f(1)"
        );

    assertThat(deadReachable(graph)).isTrue();
  }

  @Test
  void aDivergingBlockOrMacroUnderCfgEndsNoLaterCode() {
    final ControlFlowGraph block =
        RustFlowFixtures.graph(
            "fn f() { #[cfg(not(unix))] { panic!(\"x\"); } let dead = 2; }",
            "f(0)"
        );
    final ControlFlowGraph macro =
        RustFlowFixtures.graph("fn f() { #[cfg(not(unix))] panic!(\"x\"); let dead = 2; }", "f(0)");

    assertThat(deadReachable(block)).isTrue();
    assertThat(deadReachable(macro)).isTrue();
  }

  private static boolean deadReachable(final ControlFlowGraph graph) {
    final List<Integer> dead =
        graph.blocks().stream()
            .filter(block -> block.accesses().stream().anyMatch(a -> "dead".equals(a.name())))
            .map(BasicBlock::id)
            .toList();
    return RustFlowFixtures.reachable(graph).containsAll(dead) && !dead.isEmpty();
  }
}
