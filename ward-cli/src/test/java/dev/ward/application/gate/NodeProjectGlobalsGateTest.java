package dev.ward.application.gate;

import static dev.ward.application.gate.NodeGlobalsHarness.APP;
import static dev.ward.application.gate.NodeGlobalsHarness.USE;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The globals a Node project declares in declaration files reach {@code no-undef} (#965). */
class NodeProjectGlobalsGateTest {
  @TempDir Path root;

  private NodeGlobalsHarness harness() {
    return new NodeGlobalsHarness(root);
  }

  @Test
  void aNameFromAScriptDeclarationFileIsDefined() throws IOException {
    harness().write(
        "types/env.d.ts",
        "declare const __DEV__: boolean;\ninterface Thenable<T> {}\n"
    );
    harness().write(APP, USE);

    assertThat(harness().undefined()).isEmpty();
  }

  @Test
  void aNameFromADeclareGlobalBlockOfAModuleDeclarationFileIsDefined() throws IOException {
    harness().write(
        "types/env.d.ts",
        "export {};\ndeclare global { var __DEV__: boolean; interface Thenable<T> {} }\n"
    );
    harness().write(APP, USE);

    assertThat(harness().undefined()).isEmpty();
  }

  @Test
  void aModuleDeclarationFileDeclaresNothingGlobalOutsideItsGlobalBlock() throws IOException {
    harness().write("types/env.d.ts", "export declare const __DEV__: boolean;\nexport {};\n");
    harness().write(APP, USE);

    assertThat(harness().undefined()).containsExactlyInAnyOrder("__DEV__", "Thenable");
  }

  @Test
  void anotherNameIsStillUndefined() throws IOException {
    harness().write("types/env.d.ts", "declare const __DEV__: boolean;\n");
    harness().write(APP, "if (__DEV__) { missing(); }\n");

    assertThat(harness().undefined()).containsExactly("missing");
  }

  @Test
  void aChangedDeclarationIsSeenAgainByTheCachedRun() throws IOException {
    harness().write(
        "types/env.d.ts",
        "declare const __DEV__: boolean;\ninterface Thenable<T> {}\n"
    );
    harness().write(APP, USE);
    assertThat(harness().undefined()).isEmpty();

    harness().write("types/env.d.ts", "declare const __DEV__: boolean;\n");
    assertThat(harness().undefined()).containsExactly("Thenable");
  }
}
