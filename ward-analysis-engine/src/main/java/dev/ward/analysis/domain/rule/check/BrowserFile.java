package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.Set;

/**
 * Tells whether a JavaScript or TypeScript file is browser code: it reads {@code window} or {@code
 * document} and names no server framework or Node networking module. A rule about what a server
 * requests does not apply to such a file, because its requests leave the page of the user.
 */
final class BrowserFile {
  private static final Set<String> BROWSER_GLOBALS = Set.of("window", "document");
  private static final Set<String> SERVER_MODULES =
      Set.of(
          "express",
          "fastify",
          "koa",
          "hapi",
          "@hapi/hapi",
          "restify",
          "http",
          "https",
          "node:http",
          "node:https",
          "next/server",
          "@nestjs/common",
          "@sveltejs/kit",
          "h3",
          "hono"
      );
  private static final String TEXT = "text";
  private static final String QUOTES = "[\"'`]";

  private BrowserFile() {}

  /** Whether {@code root} is a browser file. */
  static boolean is(final SyntaxNode root) {
    boolean browser = false;
    for (final SyntaxNode leaf : SyntaxWalk.leaves(root)) {
      final String text = leaf.fields().getOrDefault(TEXT, "");
      if (SERVER_MODULES.contains(text.replaceAll(QUOTES, ""))) {
        return false;
      }
      browser |= BROWSER_GLOBALS.contains(text);
    }
    return browser;
  }
}
