package dev.ward.application.project;

import dev.ward.domain.config.WardException;
import java.nio.file.Path;

/** Reports that no supported project contains the given path. */
public class ProjectNotFoundException extends WardException {
  private static final long serialVersionUID = 1L;

  /** Creates the exception naming {@code directory}, relative to the current one when inside. */
  public ProjectNotFoundException(final Path directory) {
    super("No supported project detected in " + shown(directory) + ".");
  }

  private static String shown(final Path directory) {
    final Path absolute = directory.toAbsolutePath().normalize();
    final Path current = Path.of("").toAbsolutePath().normalize();
    if (absolute.equals(current)) {
      return ".";
    }
    return absolute.startsWith(current)
        ? current.relativize(absolute).toString()
        : absolute.toString();
  }
}
