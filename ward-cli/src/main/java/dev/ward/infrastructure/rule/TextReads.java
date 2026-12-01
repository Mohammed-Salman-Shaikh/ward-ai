package dev.ward.infrastructure.rule;

import dev.ward.domain.config.WardException;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Decodes project files as strict UTF-8, so a file that is not text, such as an image with a
 * {@code .txt} name, is skipped with a warning that names it, while a file that cannot be read at
 * all stops the run with an error that names it.
 */
final class TextReads {
  private TextReads() {}

  /**
   * Reads a file, or returns nothing, after a warning, when its bytes are not valid UTF-8.
   *
   * @param file the file to read
   * @param path the project-relative path used in messages
   * @param logger the logger of the caller
   * @return the text, or empty when the file is not text
   * @throws WardException if the file cannot be read, naming {@code path}
   */
  static Optional<String> readOrSkip(final Path file, final String path, final Logger logger) {
    try {
      return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
    } catch (final CharacterCodingException notText) {
      logger.log(
          Level.WARNING,
          "ward: skipped {0}: it is not valid UTF-8 text, so it is not analysed.",
          path
      );
      return Optional.empty();
    } catch (final IOException unreadable) {
      throw unreadable(path, unreadable);
    }
  }

  /**
   * Reads a file that must be text.
   *
   * @param file the file to read
   * @param path the project-relative path used in messages
   * @return the text
   * @throws WardException if the file is not valid UTF-8 or cannot be read, naming {@code path}
   */
  static String readOrThrow(final Path file, final String path) {
    try {
      return Files.readString(file, StandardCharsets.UTF_8);
    } catch (final CharacterCodingException notText) {
      throw new WardException("Could not read " + path + ": it is not valid UTF-8 text.", notText);
    } catch (final IOException unreadable) {
      throw unreadable(path, unreadable);
    }
  }

  private static WardException unreadable(final String path, final IOException cause) {
    return new WardException(
        "Could not read " + path + ": " + cause.getClass().getSimpleName() + ".",
        cause
    );
  }
}
