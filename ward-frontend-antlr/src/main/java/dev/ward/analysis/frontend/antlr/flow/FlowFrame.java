package dev.ward.analysis.frontend.antlr.flow;

/** One open bracket of the token scan: what it opens, and how many {@code ?} wait for a colon. */
final class FlowFrame {
  /** What a bracket opens. */
  enum Kind {
    BRACE,
    CLASS,
    PARAMS,
    SPECIFIERS,
    PAREN,
    CALL,
    OTHER
  }

  private final Kind kind;
  private final boolean arrow;
  private final boolean component;
  private int ternaries;

  FlowFrame(final Kind kind, final boolean arrow, final boolean component) {
    this.kind = kind;
    this.arrow = arrow;
    this.component = component;
  }

  /** A frame that is neither arrow parameters nor a component header. */
  static FlowFrame of(final Kind kind) {
    return new FlowFrame(kind, false, false);
  }

  Kind kind() {
    return kind;
  }

  boolean arrow() {
    return arrow;
  }

  boolean component() {
    return component;
  }

  int ternaries() {
    return ternaries;
  }

  void openTernary() {
    ternaries++;
  }

  void closeTernary() {
    ternaries--;
  }
}
