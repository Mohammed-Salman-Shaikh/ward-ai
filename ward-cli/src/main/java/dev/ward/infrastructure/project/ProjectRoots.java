package dev.ward.infrastructure.project;

import dev.ward.domain.project.Project;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Moves a detected project to its aggregator and records its Git repository root. */
final class ProjectRoots {
  static final String WARD_TOML = "ward.toml";

  private ProjectRoots() {}

  /**
   * Returns the highest directory a search that starts at {@code start} may reach: {@code start}
   * itself when it holds {@code ward.toml}, else its Git top-level, else none.
   */
  static Optional<Path> searchLimit(final Path start) {
    if (Files.isRegularFile(start.resolve(WARD_TOML))) {
      return Optional.of(start);
    }
    return repositoryRoot(start);
  }

  /** Returns the parent of {@code dir}, or null when {@code dir} is the {@code limit}. */
  static Path parentWithin(final Path dir, final Optional<Path> limit) {
    return limit.filter(dir::equals).isPresent() ? null : dir.getParent();
  }

  /** Names why the project root is {@code root} for a search from {@code start}. */
  static String reason(final Path start, final Path root, final Optional<Path> limit) {
    if (root.equals(start)) {
      return "start";
    }
    return limit.isPresent() ? "enclosing-build-within-limit" : "enclosing-build";
  }

  /**
   * Returns the outermost build, up to {@code limit} and the Git top-level, that lists the project
   * as a module.
   */
  static Project aggregatorOf(final Project project, final Optional<Path> limit) {
    Project result = project;
    Path dir = project.root();
    Path parent = dir.getParent();
    while (parent != null
        && !limit.map(dir::equals).orElse(false)
        && !Files.exists(dir.resolve(FileSystemProjectInspection.GIT))) {
      if (BuildModules.isModuleOf(parent, result.root())) {
        result = FileSystemProjectInspection.projectAt(parent).orElse(result);
      }
      dir = parent;
      parent = dir.getParent();
    }
    return result;
  }

  /** Sets the nearest enclosing directory with a {@code .git} entry as the repository root. */
  static Project inRepository(final Project project) {
    return repositoryRoot(project.root()).map(project::withRepositoryRoot).orElse(project);
  }

  private static Optional<Path> repositoryRoot(final Path start) {
    for (Path dir = start; dir != null; dir = dir.getParent()) {
      if (Files.exists(dir.resolve(FileSystemProjectInspection.GIT))) {
        return Optional.of(dir);
      }
    }
    return Optional.empty();
  }
}
