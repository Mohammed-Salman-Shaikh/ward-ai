package dev.ward.analysis.frontend.antlr.flow;

import java.util.ArrayDeque;
import java.util.Deque;

/** The stack of open brackets that the token scan of {@link FlowStripper} keeps. */
final class FlowFrames {
  private final Deque<FlowFrame> frames = new ArrayDeque<>();

  FlowFrames() {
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
}
