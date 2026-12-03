package dev.ward.application.gate;

import static dev.ward.application.gate.NodeGlobalsHarness.APP;
import static dev.ward.application.gate.NodeGlobalsHarness.USE;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The globals a Node project lists in its tool configs reach {@code no-undef} (#965). */
class NodeProjectGlobalsConfigGateTest {
  @TempDir Path root;

  private NodeGlobalsHarness harness() {
    return new NodeGlobalsHarness(root);
  }

  @Test
  void globalsOfAFlatEslintConfigAreDefined() throws IOException {
    harness().write(
        "eslint.config.mjs",
        "export default [{ languageOptions: { globals: { __DEV__: 'readonly', Thenable: true,"
            + " gone: 'off', ...globals.node } } }];\n"
    );
    harness().write(APP, USE + "gone();\n");

    assertThat(harness().undefined()).containsExactly("gone");
  }

  @Test
  void globalsOfALegacyEslintConfigAndOfBiomeAreDefined() throws IOException {
    harness().write(".eslintrc.json", "{ \"globals\": { \"__DEV__\": \"writable\" } }\n");
    harness().write("biome.json", "{ \"javascript\": { \"globals\": [\"Thenable\"] } }\n");
    harness().write(APP, USE);

    assertThat(harness().undefined()).isEmpty();
  }

  @Test
  void aTestFrameworkConfigDefinesItsGlobalsInEveryFile() throws IOException {
    harness().write(APP, "expect(1);\nit('a', () => {});\n");
    assertThat(harness().undefined()).containsExactlyInAnyOrder("expect", "it");

    harness().write("jest.config.js", "module.exports = {};\n");
    assertThat(harness().undefined()).isEmpty();
  }

  @Test
  void tsconfigTypesThatNameATestFrameworkDefineItsGlobals() throws IOException {
    harness().write(
        "tsconfig.json",
        "{ \"compilerOptions\": { \"types\": [\"node\", \"jest\"] } }\n"
    );
    harness().write(APP, "expect(1);\n");

    assertThat(harness().undefined()).isEmpty();
  }
}
