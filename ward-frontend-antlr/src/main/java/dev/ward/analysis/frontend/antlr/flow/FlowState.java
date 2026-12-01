package dev.ward.analysis.frontend.antlr.flow;

import java.util.ArrayDeque;
import java.util.Deque;

/** What the token scan of {@link FlowStripper} remembers between tokens. */
final class FlowState {
  private final Deque<FlowFrame> frames = new ArrayDeque<>();

  private boolean headerPending;
  private boolean componentPending;
  private boolean classPending;
  private int classDepth;
  private boolean declaring;
  private int declDepth;
  private boolean expectBinding;
  private int annotationAt = -1;

  FlowState() {
    frames.push(FlowFrame.of(FlowFrame.Kind.BRACE));
  }

  int depth() {
    return frames.size();
  }

  FlowFrame top() {
    return frames.peek();
  }

  void push(final FlowFrame frame) {
    frames.push(frame);
  }

  FlowFrame pop() {
    return frames.pop();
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
    return classPending && frames.size() == classDepth;
  }

  void classPending(final boolean pending) {
    this.classPending = pending;
  }

  /** Remembers that a class header starts at the current depth. */
  void startClass() {
    classPending = true;
    classDepth = frames.size();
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
    declDepth = frames.size();
    expectBinding = true;
  }

  /** Tells whether a declaration list is open at exactly this depth. */
  boolean inDeclarationList() {
    return declaring && frames.size() == declDepth;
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
