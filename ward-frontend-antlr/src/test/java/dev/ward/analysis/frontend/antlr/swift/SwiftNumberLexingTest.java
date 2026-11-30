package dev.ward.analysis.frontend.antlr.swift;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.junit.jupiter.api.Test;

/** How the Swift lexer splits numbers around a dot (#929). */
class SwiftNumberLexingTest {
  private static List<Token> numberTokens(final String text) {
    final SwiftLexer lexer = new SwiftLexer(CharStreams.fromString(text));
    return lexer.getAllTokens().stream()
        .filter(token -> Character.isDigit(token.getText().charAt(0)))
        .<Token> map(token -> token)
        .toList();
  }

  private static List<String> floats(final String text) {
    return numberTokens(text).stream()
        .filter(token -> token.getType() == SwiftLexer.Floating_point_literal)
        .map(Token::getText)
        .toList();
  }

  @Test
  void aDecimalIsOneFloatingPointLiteral() {
    assertThat(floats("let x = 0.1")).containsExactly("0.1");
    assertThat(numberTokens("let x = 0.1")).hasSize(1);
  }

  @Test
  void aFloatAfterARangeOperatorIsOneLiteral() {
    assertThat(floats("1...0.5")).containsExactly("0.5");
  }

  @Test
  void aKeyPathTupleIndexIsNotAFloat() {
    assertThat(floats("\\.0.1")).isEmpty();
    assertThat(numberTokens("\\.0.1")).extracting(Token::getText).containsExactly("0", "1");
  }

  @Test
  void aTupleMemberChainIsNotAFloat() {
    assertThat(floats("t.1.0")).isEmpty();
    assertThat(numberTokens("t.1.0")).extracting(Token::getText).containsExactly("1", "0");
  }
}
