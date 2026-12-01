package dev.ward.analysis.frontend.antlr.flow;

/** The function and class headers whose body has not opened yet. */
final class FlowHeaders {
  private final FlowFrames frames;
  private boolean headerPending;
  private boolean componentPending;
  private boolean classPending;
  private int classDepth;

  FlowHeaders(final FlowFrames frames) {
    this.frames = frames;
  }

  boolean headerPending() {
    return headerPending;
  }

  void headerPending(final boolean pending) {
    this.headerPending = pending;
  }

  boolean componentPending() {
    return componentPending;
  }

  void componentPending(final boolean pending) {
    this.componentPending = pending;
  }

  /** Tells whether a class header was seen and its body has not opened yet at this depth. */
  boolean atClassHeader() {
    return classPending && frames.depth() == classDepth;
  }

  void classPending(final boolean pending) {
    this.classPending = pending;
  }

  /** Remembers that a class header starts at the current depth. */
  void startClass() {
    classPending = true;
    classDepth = frames.depth();
  }
}
