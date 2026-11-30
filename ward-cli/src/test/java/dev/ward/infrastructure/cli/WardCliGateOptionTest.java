package dev.ward.infrastructure.cli;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.JsonTree;
import java.io.IOException;
import java.nio.file.Files;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

/** {@code ward check --gate}: runs the named checks without profiles. */
@DisabledOnOs(OS.WINDOWS)
class WardCliGateOptionTest extends WardCliIntegrationSupport {
  private static final String GATE = "--gate";
  private static final String LINT = "lint";

  @BeforeEach
  void configure() throws IOException {
    Files.writeString(project.resolve(WARD_TOML), """
        version = 2
        [checks.format]
        command = "./mvnw spotless:check"
        [checks.lint]
        profiles = ["ci"]
        command = "./mvnw lint:check"
        """);
  }

  @Test
  void runsOnlyTheNamedGateAndKeepsTheJsonShape() {
    assertThat(run(CHECK, "-C", project.toString(), FORMAT_OPTION, JSON, GATE, LINT))
        .isEqualTo(ExitCodes.OK);

    final JsonTree report = JsonTree.parse(out.toString());
    assertThat(report.get(CHECKS).size()).isEqualTo(1);
    assertThat(report.get(CHECKS).get(0).get("name").asString()).isEqualTo(LINT);
    assertThat(report.get(STATUS).asString()).isEqualTo("PASSED");
  }

  @Test
  void acceptsACommaSeparatedListAndARepeatedOption() {
    assertThat(
        run(CHECK, "-C", project.toString(), FORMAT_OPTION, JSON, GATE, "lint,format", GATE, LINT)
    )
        .isEqualTo(ExitCodes.OK);

    assertThat(JsonTree.parse(out.toString()).get(CHECKS).size()).isEqualTo(2);
  }

  @Test
  void cannotBeCombinedWithProfile() {
    assertThat(run(CHECK, "-C", project.toString(), GATE, LINT, "--profile", "ci"))
        .isEqualTo(ExitCodes.ERROR);
    assertThat(err.toString()).contains("--gate cannot be combined with --profile");
  }

  @Test
  void anUnknownNameListsTheAvailableChecks() {
    assertThat(run(CHECK, "-C", project.toString(), GATE, "foo")).isEqualTo(ExitCodes.ERROR);
    assertThat(err.toString()).contains("foo").contains("format").contains(LINT);
  }
}
