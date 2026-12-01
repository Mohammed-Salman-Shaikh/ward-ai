package dev.ward.application.gate;

import dev.ward.domain.config.GateConfiguration;
import dev.ward.domain.gate.SkippedQualityGate;
import dev.ward.domain.gate.SupportedQualityGates;
import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Project;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** What the gate factory decides from the build of the project: which gates need one, and how. */
final class BuildGateSupport {
  // These run or read the build of the project: a sources-only project has none to run.
  private static final Set<String> BUILD_TOOL_GATES =
      Set.of(
          "tests",
          "compile",
          SupportedQualityGates.COVERAGE,
          SupportedQualityGates.CRAP,
          SupportedQualityGates.MUTATION,
          SupportedQualityGates.STRYKER,
          SupportedQualityGates.MUTMUT,
          SupportedQualityGates.CARGO_MUTANTS,
          SupportedQualityGates.STRYKER_NET
      );
  private BuildGateSupport() {}

  static boolean needsMissingBuild(final GateConfiguration check, final Project project) {
    return project != null
        && project.buildTool() == BuildTool.NONE
        && BUILD_TOOL_GATES.contains(check.type());
  }

  static SkippedQualityGate skipped(final GateConfiguration check, final Project project) {
    return needsMissingBuild(check, project) && check.enabled()
        ? new SkippedQualityGate(
            check.name(),
            "Needs a build tool; no root build found. Run it from a nested build or add a root"
                + " manifest."
        )
        : new SkippedQualityGate(check.name());
  }

  static List<String> testsCommand(final List<String> configured, final Project project) {
    if (project != null
        && !project.wrapperAvailable()
        && !configured.isEmpty()
        && ("./mvnw".equals(configured.getFirst())
            || "mvnw".equals(configured.getFirst())
            || "./gradlew".equals(configured.getFirst())
            || "gradlew".equals(configured.getFirst()))) {
      final List<String> fallback = new ArrayList<>(configured);
      fallback.set(0, project.buildTool() == BuildTool.GRADLE ? "gradle" : "mvn");
      return fallback;
    }
    return configured;
  }
}
