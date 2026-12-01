package dev.ward.analysis.domain.python;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/** Tells whether the tokens of a value are a collection that the program itself fixes. */
final class PythonFixedTokens {
  private static final String EQUALS = "=";
  private static final String LAMBDA = "lambda";
  private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_]\\w*");
  private static final Pattern CONSTANT =
      Pattern.compile("(?:[rRbBuU]{0,2}(?:'[^{]*'|\"[^{]*\")|\\d[\\w.]*)");
  private static final Set<String> WORDS =
      Set.of("frozenset", "set", "tuple", "list", "True", "False", "None");
  private static final Set<String> PUNCTUATION =
      Set.of("[", "]", "(", ")", "{", "}", ",", ":", "-");
  private static final Set<String> REQUEST_WORDS = Set.of("request", "args", "form", "json");

  private PythonFixedTokens() {}

  /**
   * Tells whether {@code tokens} are a collection that the program fixes; a name of {@code
   * definitions}, a function or class of the file, is a constant too.
   */
  static boolean isFixed(final List<String> tokens, final Set<String> definitions) {
    return !tokens.isEmpty() && (isLiteral(tokens, definitions) || isDirectoryNames(tokens));
  }

  private static boolean isLiteral(final List<String> tokens, final Set<String> definitions) {
    return IntStream.range(0, tokens.size())
        .allMatch(index -> isConstant(tokens, index, definitions))
        && ("[".equals(tokens.get(0)) || "(".equals(tokens.get(0)) || "{".equals(tokens.get(0))
            || WORDS.contains(tokens.get(0)));
  }

  /**
   * A constant token: punctuation, a literal, a function or class of the file, or a lambda made of
   * those, whose {@code =} and the keyword before it are the way it passes a constant.
   */
  private static boolean isConstant(
      final List<String> tokens,
      final int index,
      final Set<String> definitions
  ) {
    final String token = tokens.get(index);
    return PUNCTUATION.contains(token)
        || WORDS.contains(token)
        || definitions.contains(token)
        || CONSTANT.matcher(token).matches()
        || LAMBDA.equals(token)
        || isLambdaKeyword(tokens, index);
  }

  /** The {@code =} of a keyword argument of a lambda body, or the keyword before it. */
  private static boolean isLambdaKeyword(final List<String> tokens, final int index) {
    final String token = tokens.get(index);
    final boolean keyword = index + 1 < tokens.size() && EQUALS.equals(tokens.get(index + 1));
    return (EQUALS.equals(token) || keyword && IDENTIFIER.matcher(token).matches())
        && lambdaBefore(tokens, index);
  }

  /** Whether a {@code lambda} opens the nearest enclosing element before the token. */
  private static boolean lambdaBefore(final List<String> tokens, final int index) {
    for (int back = index - 1; back >= 0; back--) {
      final String token = tokens.get(back);
      if (LAMBDA.equals(token)) {
        return true;
      }
      if (",".equals(token) || "{".equals(token)) {
        return false;
      }
    }
    return false;
  }

  private static boolean isDirectoryNames(final List<String> tokens) {
    return "[".equals(tokens.get(0))
        && tokens.contains("listdir")
        && tokens.stream().noneMatch(REQUEST_WORDS::contains);
  }
}
