package dev.ward.analysis.domain.rust;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Reports {@code receiver.iter().map(..)} that only clones or dereferences its item, where the
 * receiver is a collection whose item type the source states: the closure then gets a reference to
 * that item, so {@code cloned} or {@code copied} does the same. An item that is itself a reference,
 * or is a bare type parameter (that may not be {@code Clone}), is left alone.
 */
public final class RustMapCloneCheck extends RustReceiverCheck {
  private static final Pattern CALL =
      Pattern.compile(
          "^([A-Za-z_]\\w*)((?:\\.\\w+)*)\\.iter\\(\\)\\.map\\("
              + "(?:Clone::clone|ToOwned::to_owned|\\|(\\w+)\\|\\*\\3|\\|(\\w+)\\|\\4\\.clone\\(\\))"
              + "\\)$"
      );
  private static final Pattern TYPE_PARAMETER = Pattern.compile("^[A-Z]$");

  /** Creates the check with the message of each finding. */
  public RustMapCloneCheck(final String message) {
    super(message, List.of(CALL), RustMapCloneCheck::namedItem);
  }

  private static boolean namedItem(final Receiver receiver) {
    final String item = RustTypeText.element(receiver.written());
    return !item.isEmpty() && !item.startsWith("&") && !TYPE_PARAMETER.matcher(item).matches();
  }
}
