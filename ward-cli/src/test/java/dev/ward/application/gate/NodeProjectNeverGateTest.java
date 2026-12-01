package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Language;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A function that another file of the project declares with the return type {@code never} ends the
 * path of its callers (#963), and a change of that file is seen again by the cached run.
 */
class NodeProjectNeverGateTest {
  private static final String RULE = "ward:typescript/getter-return";
  private static final String UTIL = "src/util.ts";
  private static final String CALLER = "src/app.ts";
  private static final String NEVER =
      "export function stop(note: string): never {\n  throw new Error(note);\n}\n"
          + "export const halt = (note: string): never => {\n  throw new Error(note);\n};\n";
  private static final String RETURNS =
      "export function stop(note: string): void {\n  console.log(note);\n}\n"
          + "export const halt = (note: string): void => {\n  console.log(note);\n};\n";
  private static final String NAMED_IMPORT =
      "import { stop } from \"./util\";\n"
          + "export class Box {\n  get size(): number {\n    stop(\"size\");\n  }\n}\n";
  private static final String CALLER_FINDING = CALLER + ":3";

  @TempDir Path root;

  private NoReturnHarness harness() {
    return new NoReturnHarness(root, RULE, Language.TYPESCRIPT, BuildTool.NPM);
  }

  private void project(final String util, final String caller) throws IOException {
    harness().write(UTIL, util);
    harness().write(CALLER, caller);
  }

  @Test
  void aNeverFunctionImportedByNameEndsThePath() throws IOException {
    project(NEVER, NAMED_IMPORT);

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aNeverArrowFunctionImportedByNameEndsThePath() throws IOException {
    project(NEVER, NAMED_IMPORT.replace("stop", "halt"));

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void anAliasedImportEndsThePath() throws IOException {
    project(NEVER, NAMED_IMPORT.replace("{ stop }", "{ stop as quit }").replace("stop(", "quit("));

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aNeverFunctionCalledThroughANamespaceImportEndsThePath() throws IOException {
    project(
        NEVER,
        "import * as util from \"./util\";\n"
            + "export class Box {\n  get size(): number {\n    util.stop(\"size\");\n  }\n}\n"
    );

    assertThat(harness().findings()).isEmpty();
  }

  @Test
  void aFunctionOfTheSameNameThatReturnsStillReports() throws IOException {
    project(RETURNS, NAMED_IMPORT);

    assertThat(harness().findings()).containsExactly(CALLER_FINDING);
  }

  @Test
  void aNeverFunctionOfAnotherFileThatIsNotImportedStillReports() throws IOException {
    project(NEVER, NAMED_IMPORT.replace("./util", "./other"));
    harness().write("src/other.ts", RETURNS);

    assertThat(harness().findings()).containsExactly(CALLER_FINDING);
  }

  @Test
  void aChangeOfTheHelperIsSeenAgainByTheCachedRun() throws IOException {
    project(NEVER, NAMED_IMPORT);
    assertThat(harness().findings()).isEmpty();

    harness().write(UTIL, RETURNS);
    assertThat(harness().findings()).containsExactly(CALLER_FINDING);

    harness().write(UTIL, NEVER);
    assertThat(harness().findings()).isEmpty();
  }
}
