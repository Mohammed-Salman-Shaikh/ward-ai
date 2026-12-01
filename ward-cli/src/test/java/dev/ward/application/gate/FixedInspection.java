package dev.ward.application.gate;

import dev.ward.domain.project.DiscoveredProject;
import dev.ward.domain.project.Project;
import dev.ward.domain.project.ProjectInspection;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** Discovery that finds a fixed list of projects. */
record FixedInspection(
    Project project,
    List<DiscoveredProject> found
) implements ProjectInspection {
  @Override
  public Optional<Project> detect(final Path start) {
    return Optional.of(project);
  }

  @Override
  public List<DiscoveredProject> discover(final Path start) {
    return found;
  }
}
