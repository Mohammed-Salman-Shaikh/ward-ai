package dev.ward.infrastructure.cli;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.inject.Inject;
import javax.inject.Named;
import picocli.CommandLine.IVersionProvider;

/** Supplies the Ward version for {@code --version} and the report header. */
public class VersionProvider implements IVersionProvider {
  private static final Logger LOGGER = Logger.getLogger(VersionProvider.class.getName());
  private static final String RESOURCE = "version.properties";
  private static final String FALLBACK = "dev";
  private static final String KEY = "version=";
  private static final String BUILD_KEY = "build=";

  private final String version;

  /** Creates a provider for the version of this build. */
  public VersionProvider() {
    this(current());
  }

  /** Creates a provider for {@code version}. */
  @Inject
  public VersionProvider(@Named("ward.version") final String version) {
    this.version = version;
  }

  /** Reads the build version from a filtered classpath resource, which native images retain. */
  public static String current() {
    return read(VersionProvider.class.getResourceAsStream(RESOURCE));
  }

  /**
   * Names the analyzer for the analysis cache: the version, plus the build time when the build
   * recorded one, so two builds of the same version never share cached results.
   */
  public static String engine() {
    final String build = value(VersionProvider.class.getResourceAsStream(RESOURCE), BUILD_KEY);
    return build.isEmpty() ? current() : current() + "+" + build;
  }

  static String read(final InputStream resource) {
    final String version = value(resource, KEY);
    return version.isEmpty() ? FALLBACK : version;
  }

  /** The value of {@code key} in the resource, or empty when it is missing or unfiltered. */
  static String value(final InputStream resource, final String key) {
    if (resource == null) {
      LOGGER.log(Level.FINE, "event=version-resource-missing fallback=dev");
      return "";
    }
    final String content;
    try (InputStream stream = resource) {
      content = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (final IOException exception) {
      LOGGER.log(Level.FINE, "event=version-resource-unreadable fallback=dev");
      return "";
    }
    final String value =
        content
            .lines()
            .filter(line -> line.startsWith(key))
            .map(line -> line.substring(key.length()).strip())
            .findFirst()
            .orElse("");
    return value.startsWith("${") ? "" : value;
  }

  @Override
  public String[] getVersion() {
    return new String[] {"ward " + version};
  }
}
