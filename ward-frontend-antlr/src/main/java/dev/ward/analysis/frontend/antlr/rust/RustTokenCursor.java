package dev.ward.analysis.frontend.antlr.rust;

import org.antlr.v4.runtime.BufferedTokenStream;
import org.antlr.v4.runtime.Token;

/**
 * Walks the tokens of the default channel forward from a position of a buffered token stream,
 * without moving the stream, for {@link RustQuickPrediction}. It reads the buffer by index, so a
 * scan costs one step per token, where {@code LT(k)} would step over the first {@code k} tokens
 * again.
 */
final class RustTokenCursor {
  private final BufferedTokenStream stream;
  private int index;

  /**
   * Starts at the next token of the default channel from the stream's position, after the stream
   * has read every token of its source.
   *
   * @param stream the token stream of the parser
   */
  RustTokenCursor(final BufferedTokenStream stream) {
    this.stream = stream;
    stream.fill();
    this.index = stream.index();
    skipHidden();
  }

  /** Returns the type of the current token, which is {@link Token#EOF} at the end. */
  int type() {
    return stream.get(index).getType();
  }

  /** Returns the type of the token of the default channel after the current one. */
  int nextType() {
    final int here = index;
    advance();
    final int next = type();
    index = here;
    return next;
  }

  /** Moves to the next token of the default channel; the end of the tokens stays the end. */
  void advance() {
    if (type() != Token.EOF) {
      index++;
      skipHidden();
    }
  }

  private void skipHidden() {
    while (stream.get(index).getChannel() != Token.DEFAULT_CHANNEL
        && stream.get(index).getType() != Token.EOF) {
      index++;
    }
  }
}
