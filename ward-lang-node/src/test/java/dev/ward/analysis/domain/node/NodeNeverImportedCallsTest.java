package dev.ward.analysis.domain.node;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** Which expression statements of a file call a never-returning function of another file. */
class NodeNeverImportedCallsTest {
  private static final String HELPER_STOP = NodeModuleNames.of("src/util.ts") + ".stop";
  private static final Set<String> PROJECT = Set.of(HELPER_STOP);

  @Test
  void aCallOfANamedImportThatTheProjectDeclaresNeverReturns() {
    assertThat(
        NodeNeverFixtures.isNever(
            "import { stop } from \"./util\";\n" + NodeNeverFixtures.CALL_STOP,
            PROJECT
        )
    ).isTrue();
  }

  @Test
  void aCallOfAnImportThatTheProjectDoesNotDeclareNeverReturnsReturns() {
    assertThat(
        NodeNeverFixtures.isNever(
            "import { stop } from \"./other\";\n" + NodeNeverFixtures.CALL_STOP,
            PROJECT
        )
    ).isFalse();
  }

  @Test
  void aCallThroughANamespaceImportNeverReturns() {
    assertThat(
        NodeNeverFixtures.isNever("import * as util from \"./util\";\nutil.stop(\"x\");\n", PROJECT)
    )
        .isTrue();
  }

  @Test
  void aCallThroughANamespaceImportOfAnotherMemberReturns() {
    assertThat(
        NodeNeverFixtures.isNever(
            "import * as util from \"./util\";\nutil.other(\"x\");\n",
            PROJECT
        )
    )
        .isFalse();
  }

  @Test
  void aCallOfAMemberOfAnUnimportedReceiverReturns() {
    assertThat(NodeNeverFixtures.isNever("util.stop(\"x\");\n", PROJECT)).isFalse();
  }

  @Test
  void aCallThroughANamespaceImportOfAPackageReturns() {
    assertThat(
        NodeNeverFixtures.isNever("import * as util from \"lodash\";\nutil.stop(\"x\");\n", PROJECT)
    )
        .isFalse();
  }
}
