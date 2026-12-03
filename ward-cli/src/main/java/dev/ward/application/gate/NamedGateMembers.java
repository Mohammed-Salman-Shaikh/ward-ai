package dev.ward.application.gate;

import dev.ward.application.project.ProjectDetector;
import dev.ward.application.project.ProjectNotFoundException;
import dev.ward.domain.config.WardConfiguration;
import dev.ward.domain.config.WardConfigurationReader;
import dev.ward.domain.gate.CheckReport;
import dev.ward.domain.project.Project;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Narrows a run with named gates to the gates that a workspace member defines. */
final class NamedGateMembers {
  private final ProjectDetector detector;
  private final WardConfigurationReader configurationReader;

  NamedGateMembers(
      final ProjectDetector detector,
      final WardConfigurationReader configurationReader
  ) {
    this.detector = detector;
    this.configurationReader = configurationReader;
  }

  /**
   * Runs {@code run} in a member with the named gates it defines; a member that defines none of
   * them is skipped, because only the root must know the name.
   */
  CheckReport run(
      final Path directory,
      final CheckRunOptions options,
      final Function<CheckRunOptions,
      CheckReport> run
  ) {
    if (options.gates().isEmpty()) {
      return run.apply(options);
    }
    final Project project = detector.detect(directory).orElseThrow(
        () -> new ProjectNotFoundException(directory)
    );
    final Set<String> defined =
        configurationReader.read(project.root().resolve(WardConfiguration.FILE_NAME))
            .checks()
            .keySet();
    final Set<String> own =
        options.gates().stream().filter(defined::contains).collect(Collectors.toSet());
    return own.isEmpty()
        ? new CheckReport(project, List.of())
        : run.apply(options.withGates(own));
  }
}
