package dev.ward.analysis.frontend.antlr.rust;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Token;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The Rust lexer caches its start state, so a token costs a step of its DFA and not a closure over
 * every lexer rule (#919), and its predicates still decide shebang lines and float literals.
 */
class RustLexerTest {
  @ParameterizedTest
  @ValueSource(
      strings = {
          "fn main() { let x = 1; }",
          "let t = a.0.1; let f = 1.5f32; let g = 2.;",
          "#!/usr/bin/env rust\nfn main() {}",
      }
  )
  void startStateIsCachedAfterTheFirstToken(final String source) {
    final RustLexer lexer = new RustLexer(CharStreams.fromString(source));

    lexer.getAllTokens();

    assertThat(lexer.getInterpreter().decisionToDFA[Lexer.DEFAULT_MODE].s0).isNotNull();
  }

  @Test
  void shebangCountsOnlyAtTheStartOfTheFile() {
    assertThat(types("#!/usr/bin/env run\nfn a() {}")).first().isEqualTo(RustLexer.SHEBANG);
    assertThat(types("﻿#!/usr/bin/env run\n")).first().isEqualTo(RustLexer.SHEBANG);
    assertThat(types("#![allow(dead_code)]")).doesNotContain(RustLexer.SHEBANG);
    assertThat(types("fn a() {}\n#!/usr/bin/env run\n")).doesNotContain(RustLexer.SHEBANG);
  }

  @Test
  void floatLiteralLeavesTupleIndexesAndMethodCallsAlone() {
    assertThat(types("t.0.1"))
        .containsExactly(
            RustLexer.NON_KEYWORD_IDENTIFIER,
            RustLexer.DOT,
            RustLexer.INTEGER_LITERAL,
            RustLexer.DOT,
            RustLexer.INTEGER_LITERAL
        );
    assertThat(types("1.max(2)")).startsWith(RustLexer.INTEGER_LITERAL, RustLexer.DOT);
    assertThat(types("1.5f32")).containsExactly(RustLexer.FLOAT_LITERAL);
    assertThat(types("2.")).containsExactly(RustLexer.FLOAT_LITERAL);
    assertThat(types("1e10")).containsExactly(RustLexer.FLOAT_LITERAL);
  }

  private static List<Integer> types(final String source) {
    return new RustLexer(CharStreams.fromString(source)).getAllTokens().stream()
        .filter(token -> token.getChannel() == Token.DEFAULT_CHANNEL || isShebang(token))
        .map(Token::getType)
        .toList();
  }

  private static boolean isShebang(final Token token) {
    return token.getType() == RustLexer.SHEBANG;
  }
}
