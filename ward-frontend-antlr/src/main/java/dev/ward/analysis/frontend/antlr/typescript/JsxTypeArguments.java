package dev.ward.analysis.frontend.antlr.typescript;

/**
 * Tells the lexer whether a {@code >} closes the type arguments of a JSX element name, like {@code
 * <List<T>>}, and so returns to the tag. It counts the angle-bracket depth inside those type
 * arguments; zero outside them. Type arguments hold no JSX, so one counter is enough.
 */
public final class JsxTypeArguments {
  private int depth;

  /** Enters the type arguments after a JSX element name; they are lexed in the default mode. */
  public void enter() {
    depth = 1;
  }

  /**
   * Tells whether a {@code >} closes the type arguments of a JSX element name.
   *
   * @return {@code true} at the outermost closing angle bracket of those type arguments
   */
  public boolean atEnd() {
    return depth == 1;
  }

  /** Leaves the type arguments of a JSX element name. */
  public void leave() {
    depth = 0;
  }

  /** Counts a nested {@code <} inside the type arguments of a JSX element name. */
  public void angleOpened() {
    if (depth > 0) {
      depth++;
    }
  }

  /** Counts a nested {@code >} inside the type arguments of a JSX element name. */
  public void angleClosed() {
    if (depth > 0) {
      depth--;
    }
  }
}
