package dev.ward.analysis.domain.node;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.port.ProjectContext;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The names a project declares outside its sources. */
final class NodeProjectGlobalsTest {
  @Test
  void objectEntriesDeclareTheirKeysExceptOffOnes() {
    assertThat(
        NodeProjectGlobals.configured(
            "globals: { a: true, 'b': 'readonly', \"c\": \"off\", d: false, ...x.y }"
        )
    )
        .containsExactlyInAnyOrder("a", "b");
  }

  @Test
  void arrayEntriesDeclareTheirStrings() {
    assertThat(NodeProjectGlobals.configured("{\"globals\": [\"One\", 'Two']}"))
        .containsExactlyInAnyOrder("One", "Two");
  }

  @Test
  void aTextWithoutGlobalsDeclaresNothing() {
    assertThat(NodeProjectGlobals.configured("{\"rules\": {\"no-undef\": \"off\"}}")).isEmpty();
  }

  @Test
  void anUnclosedBlockStopsAtTheEndOfTheText() {
    assertThat(NodeProjectGlobals.configured("globals: { a: true")).containsExactly("a");
  }

  @Test
  void aScriptDeclarationFileDeclaresEveryTopLevelName() {
    assertThat(
        ambient(
            "declare const A: 1;\ndeclare var B, C: 2;\ninterface D {}\ntype E = 1;\n"
                + "declare function f(): void;\ndeclare class G {}\ndeclare enum H { x }\n"
                + "declare namespace I { const y: 1 }\ndeclare module 'm' { const z: 1 }\n"
        )
    )
        .containsExactlyInAnyOrder("A", "B", "C", "D", "E", "f", "G", "H", "I");
  }

  @Test
  void aModuleDeclarationFileDeclaresOnlyItsGlobalBlock() {
    assertThat(
        ambient(
            "import type { T } from 'x';\ndeclare const Hidden: T;\n"
                + "declare global { const Shown: T; interface Box {} }\n"
        )
    )
        .containsExactlyInAnyOrder("Shown", "Box");
  }

  @Test
  void aTestConfigNamesTheFrameworkGlobals() {
    final ProjectContext project =
        new ProjectContext(
            List.of(),
            Map.of("packages/a/jest.config.js", "module.exports = {};"),
            new AntlrLanguageFrontend()
        );

    assertThat(NodeProjectGlobals.of(project)).contains("expect", "describe", "vi");
  }

  private static Set<String> ambient(final String text) {
    final SourceUnit unit = new SourceUnit("types.d.ts", AnalysisLanguage.TYPESCRIPT, text);
    return NodeAmbientGlobals.ambient(new AntlrLanguageFrontend().parse(unit).tree());
  }
}
