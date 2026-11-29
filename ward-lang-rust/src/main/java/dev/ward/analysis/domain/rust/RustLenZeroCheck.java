package dev.ward.analysis.domain.rust;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reports a comparison of {@code receiver.len()} with zero where the receiver is a type of the
 * standard library that has {@code is_empty}: a slice, array, {@code Vec}, {@code VecDeque},
 * {@code String}, {@code str}, or a map or set. A receiver of another type, or of a type the file
 * does not state (an iterator, a type of another crate), is left alone, as is the body of an
 * {@code is_empty} function.
 */
public final class RustLenZeroCheck extends RustReceiverCheck {
  private static final String RECEIVER = "([A-Za-z_]\\w*)((?:\\.\\w+)*)\\.len\\(\\)";
  private static final Pattern RECEIVER_FIRST =
      Pattern.compile("^" + RECEIVER + "(?:==0|!=0|>0|>=1|<1)$");
  private static final Pattern ZERO_FIRST = Pattern.compile("^0(?:==|!=|<)" + RECEIVER + "$");
  private static final Set<String> WITH_IS_EMPTY =
      Set.of(RustTypeNames.SEQUENCE, "String", "str", "HashMap", "HashSet", "BTreeMap", "BTreeSet");
  private static final String IS_EMPTY = "is_empty";

  /** Creates the check with the message of each finding. */
  public RustLenZeroCheck(final String message) {
    super(
        message,
        List.of(RECEIVER_FIRST, ZERO_FIRST),
        receiver -> WITH_IS_EMPTY.contains(receiver.type()) && !IS_EMPTY.equals(receiver.function())
    );
  }
}
