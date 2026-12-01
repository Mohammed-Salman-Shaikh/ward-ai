package dev.ward.application.gate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.domain.FakeCommandExecutor;
import dev.ward.domain.config.GateConfiguration;
import dev.ward.domain.config.WardConfiguration;
import dev.ward.domain.gate.GateResult;
import dev.ward.domain.gate.GateStatus;
import dev.ward.domain.gate.QualityGate;
import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Framework;
import dev.ward.domain.project.Language;
import dev.ward.domain.project.Project;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A project with no build tool skips the gates that need one, and says why. */
class SourcesOnlyGatesTest {
  private static final Path ROOT = Path.of("/repo");

  private static List<GateResult> run(final BuildTool tool, final String... names) {
    final Map<String, GateConfiguration> checks = new LinkedHashMap<>();
    Arrays.stream(names)
        .forEach(name -> checks.put(name, new GateConfiguration(name, true, List.of("true"))));
    final Project project = new Project(ROOT, Language.JAVA, tool, Framework.NONE);
    final List<QualityGate> gates =
        new QualityGateFactory(new FakeCommandExecutor(0, "", ""))
            .create(new WardConfiguration(2, checks), project);
    return gates.stream().map(gate -> gate.execute(project)).toList();
  }

  @Test
  void testsCoverageAndMutationAreSkippedWithTheMissingBuildNamed() {
    final List<GateResult> results = run(BuildTool.NONE, "tests", "coverage", "mutation");

    assertThat(results)
        .allSatisfy(
            result -> {
              assertThat(result.status()).isEqualTo(GateStatus.SKIPPED);
              assertThat(result.summary()).contains("Needs a build tool", "no root build");
            }
        );
  }

  @Test
  void aProjectWithABuildToolStillRunsTheTestsGate() {
    assertThat(run(BuildTool.MAVEN, "tests"))
        .singleElement()
        .satisfies(result -> assertThat(result.status()).isNotEqualTo(GateStatus.SKIPPED));
  }
}
