package dev.ward.infrastructure.rule;

import dev.ward.domain.FakeCommandExecutor;
import java.nio.charset.StandardCharsets;

/** Bytes that are not valid UTF-8 text, and the Git failure of a directory that is no repository. */
final class NonTextFixtures {
  private static final int GIT_FATAL = 128;

  private NonTextFixtures() {}

  /** A PNG signature followed by bytes that no UTF-8 text holds. */
  static byte[] pngSignature() {
    return "\u0089PNG\r\n\u001a\n\u00ff".getBytes(StandardCharsets.ISO_8859_1);
  }

  /** The start of a PNG followed by a byte order mark that is not UTF-8. */
  static byte[] shortPng() {
    return "\u0089PNG\u00ff\u00fe".getBytes(StandardCharsets.ISO_8859_1);
  }

  /** A JSON object holding bytes that no UTF-8 text holds. */
  static byte[] brokenJson() {
    return "{\u00ff\u00fe}".getBytes(StandardCharsets.ISO_8859_1);
  }

  /** An executor whose Git run fails because the directory is no repository. */
  static FakeCommandExecutor notARepository() {
    return new FakeCommandExecutor(GIT_FATAL, "", "not a git repository");
  }
}
