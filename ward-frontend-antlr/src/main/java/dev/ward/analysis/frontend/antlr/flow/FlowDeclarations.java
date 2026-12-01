package dev.ward.analysis.frontend.antlr.flow;

/** The {@code const}, {@code let} and {@code var} lists, and the bindings read in them. */
final class FlowDeclarations {
  private final FlowFrames frames;
  private boolean declaring;
  private int declDepth;
  private boolean expectBinding;
  private int annotationAt = -1;

  FlowDeclarations(final FlowFrames frames) {
    this.frames = frames;
  }

  boolean declaring() {
    return declaring;
  }

  void declaring(final boolean value) {
    this.declaring = value;
  }

  int declDepth() {
    return declDepth;
  }

  /** Remembers that a {@code const}, {@code let} or {@code var} list starts at this depth. */
  void startDeclaration() {
    declaring = true;
    declDepth = frames.depth();
    expectBinding = true;
  }

  /** Tells whether a declaration list is open at exactly this depth. */
  boolean inDeclarationList() {
    return declaring && frames.depth() == declDepth;
  }

  /** Tells whether the next name or pattern of an open declaration list is a binding. */
  boolean atBinding() {
    return expectBinding && inDeclarationList();
  }

  void expectBinding(final boolean expect) {
    this.expectBinding = expect;
  }

  int annotationAt() {
    return annotationAt;
  }

  /** Remembers the token index where the binding just read may carry a type annotation. */
  void bindingRead(final int annotation) {
    this.annotationAt = annotation;
    this.expectBinding = false;
  }
}
