package dev.ward.analysis.domain.node;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Which expression statements of a file call a function of the same file that never returns. */
class NodeNeverCallsTest {
  @Test
  void declaredFindsFunctionsAndArrowConstantsThatReturnNever() {
    final SyntaxNode tree =
        NodeNeverFixtures.parse(
            "function stop(m: string): never { throw new Error(m); }\n"
                + "const halt = (m: string): never => { throw new Error(m); };\n"
                + "function fine(): void {}\n"
                + "const other = (): number => 1;\n"
        );

    assertThat(NodeNeverCalls.declared(tree)).containsExactlyInAnyOrder("stop", "halt");
  }

  @Test
  void aCallOfALocalNeverFunctionNeverReturns() {
    assertThat(
        NodeNeverFixtures.isNever(
            "function stop(m: string): never { throw new Error(m); }\n" + NodeNeverFixtures.CALL_STOP,
            Set.of()
        )
    ).isTrue();
  }

  @Test
  void aCallOfAnotherFunctionReturns() {
    assertThat(
        NodeNeverFixtures.isNever(
            "function stop(m: string): never { throw new Error(m); }\nfine(\"x\");\n",
            Set.of()
        )
    ).isFalse();
  }

  @Test
  void aFileWithNoNeverFunctionHasNoNeverCall() {
    assertThat(NodeNeverFixtures.isNever(NodeNeverFixtures.CALL_STOP, Set.of())).isFalse();
  }
}
