package dev.ward.analysis.domain.rust;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Reports {@code receiver.get(0)} where the receiver is a slice, array, {@code Vec} or {@code
 * VecDeque}, as Clippy's {@code get_first} does. The receiver's type is what the source states: a
 * parameter, a {@code let}, a loop or closure item, {@code self}, or a field of {@code self}. A
 * receiver of any other type, or of a type the file does not state, is left alone.
 */
public final class RustGetFirstCheck extends RustReceiverCheck {
  private static final Pattern CALL =
      Pattern.compile("^([A-Za-z_]\\w*)((?:\\.\\w+)*)\\.get\\(0\\)$");

  /** Creates the check with the message of each finding. */
  public RustGetFirstCheck(final String message) {
    super(message, List.of(CALL), receiver -> RustTypeNames.SEQUENCE.equals(receiver.type()));
  }
}
