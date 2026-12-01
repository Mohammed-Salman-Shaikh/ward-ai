package dev.ward.analysis.frontend.antlr.flow;

/** What the token scan of {@link FlowStripper} remembers between tokens. */
final class FlowState {
  private final FlowFrames frames = new FlowFrames();
  private final FlowHeaders headers = new FlowHeaders(frames);
  private final FlowDeclarations declarations = new FlowDeclarations(frames);

  FlowFrames frames() {
    return frames;
  }

  FlowHeaders headers() {
    return headers;
  }

  FlowDeclarations declarations() {
    return declarations;
  }
}
