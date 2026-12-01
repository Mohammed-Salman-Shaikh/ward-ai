package dev.ward.application.init.swift;

import dev.ward.application.init.InitInputs;
import dev.ward.application.init.SwiftPorts;
import dev.ward.domain.config.WardException;
import dev.ward.domain.init.QualityPreset;
import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Project;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

/** Picks the Swift tool configuration of a SwiftPM or Xcode project from what it contains. */
final class SwiftToolSelection {
  private static final int SINGLE_SCHEME = 1;
  private static final Logger LOGGER = Logger.getLogger(SwiftToolSelection.class.getName());

  private SwiftToolSelection() {}

  /** Builds the tools of {@code project} from its executables, Xcode metadata and sources. */
  static SwiftTools of(final Project project, final QualityPreset preset, final InitInputs inputs) {
    final Path root = project.root();
    final SwiftPorts ports = inputs.swift();
    final boolean xcode = project.buildTool() == BuildTool.XCODE;
    return new SwiftTools(
        project.buildTool(),
        inputs.environment().inspect(root).hasExecutable(project.buildExecutable()),
        preset,
        ports.sources().of(root),
        xcode ? ports.xcode().workspace(root) : Optional.empty(),
        xcode ? xcodeScheme(project, ports) : null,
        xcode ? (ports.xcode().macOsOnly(root) ? "macOS" : "iOS Simulator") : null
    );
  }

  /** The named scheme as given, without listing the schemes, which can block on Xcode. */
  private static String xcodeScheme(final Project project, final SwiftPorts ports) {
    if (project.xcodeScheme() != null) {
      LOGGER.fine("using the Xcode scheme given with --scheme; not listing schemes");
      return project.xcodeScheme();
    }
    return scheme(ports.xcode().schemes(project.root()));
  }

  /**
   * The one shared scheme of the project. Several schemes need a choice with {@code --scheme}.
   */
  static String scheme(final List<String> schemes) {
    if (schemes.isEmpty()) {
      throw new WardException(
          "No shared Xcode scheme was found; share one in Xcode's scheme settings."
      );
    }
    if (schemes.size() > SINGLE_SCHEME) {
      throw new WardException(
          "The project has several Xcode schemes ("
              + String.join(", ", schemes)
              + "); choose one with --scheme."
      );
    }
    return schemes.getFirst();
  }
}
