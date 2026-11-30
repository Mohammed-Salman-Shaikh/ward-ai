package dev.ward.infrastructure.rule.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The tool versions of {@code parity/resolve-tools.sh} equal the versions of the pinned lists. */
final class ParityToolVersionsTest {
  private static final Pattern COORDINATE =
      Pattern.compile("[a-z.]+:(checkstyle|pmd-java|spotbugs|error_prone_core|nullaway):([0-9.]+)");

  private static final Map<String, String> TOOL_OF_ARTIFACT =
      Map.of(
          "checkstyle",
          "checkstyle",
          "pmd-java",
          "pmd",
          "spotbugs",
          "spotbugs",
          "error_prone_core",
          "errorprone",
          "nullaway",
          "nullaway"
      );

  @Test
  void resolveToolsResolvesTheVersionsOfThePinnedLists() throws IOException {
    final Map<String, String> resolved = new LinkedHashMap<>();
    final Matcher matcher = COORDINATE.matcher(script());
    while (matcher.find()) {
      resolved.put(TOOL_OF_ARTIFACT.get(matcher.group(1)), matcher.group(2));
    }
    final Map<String, String> pinned = new LinkedHashMap<>();
    resolved.keySet().forEach(tool -> pinned.put(tool, UpstreamLists.version(tool)));
    assertThat(resolved).hasSize(TOOL_OF_ARTIFACT.size()).isEqualTo(pinned);
  }

  private static String script() throws IOException {
    try (InputStream stream =
        ParityToolVersionsTest.class.getResourceAsStream("/parity/resolve-tools.sh")) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
