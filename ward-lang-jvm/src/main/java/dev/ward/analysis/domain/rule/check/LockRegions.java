package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the code that runs with a {@code java.util.concurrent.locks} lock held, as the thread
 * safety ports treat {@code synchronized}. A lock is a field of the class whose type name ends in
 * {@code Lock}, or the {@code writeLock()} of a field whose type ends in {@code ReadWriteLock}. A
 * region starts after a {@code lock()} or {@code lockInterruptibly()} statement of a block and ends
 * after the {@code unlock()} statement, or after the {@code try} statement whose {@code finally}
 * unlocks; a block that never unlocks holds the lock to its end. The then-branch of {@code if
 * (lock.tryLock())} is a region too. A lock held in a local variable or a method is not known.
 */
final class LockRegions {
  private static final Pattern ACQUIRE =
      Pattern.compile(
          "^(?:this\\.)?(\\w+)(\\.writeLock\\(\\))?\\.(?:lock|lockInterruptibly)\\(\\);$"
      );
  private static final Pattern TRY_LOCK =
      Pattern.compile("^(?:this\\.)?(\\w+)(\\.writeLock\\(\\))?\\.tryLock\\([^;]*\\)$");
  private static final String LOCK_SUFFIX = "Lock";
  private static final String READ_WRITE_SUFFIX = "ReadWriteLock";
  private static final String WRITE_LOCK = ".writeLock()";
  private static final String BLOCK = "block";
  private static final String STATEMENT = "statement";
  private static final String FINALLY = "finally";
  private static final String PAR = "parExpression";

  private LockRegions() {}

  /** Returns which children of {@code node}, a block, run with a lock held. */
  static BitSet held(final SyntaxNode node, final Map<String, FieldAccessScan.Field> fields) {
    final BitSet held = new BitSet();
    if (!BLOCK.equals(node.kind())) {
      return held;
    }
    final List<SyntaxNode> children = node.children();
    String open = "";
    for (int index = 0; index < children.size(); index++) {
      final SyntaxNode child = children.get(index);
      if (open.isEmpty()) {
        open = acquired(child, fields).orElse("");
      } else {
        held.set(index);
        open = releases(child, open) ? "" : open;
      }
    }
    return held;
  }

  /** Tells whether {@code statement} is {@code if (lock.tryLock(...))}, whose then-branch holds. */
  static boolean tryLocks(
      final SyntaxNode statement,
      final int index,
      final Map<String,
      FieldAccessScan.Field> fields
  ) {
    final List<SyntaxNode> parts = statement.children();
    return STATEMENT.equals(statement.kind())
        && !parts.isEmpty()
        && "'if'".equals(parts.get(0).kind())
        && index > 0
        && PAR.equals(parts.get(index - 1).kind())
        && lockKey(TRY_LOCK.matcher(inner(parts.get(index - 1))), fields).isPresent();
  }

  private static String inner(final SyntaxNode condition) {
    final String text = SyntaxWalk.text(condition);
    return text.startsWith("(") && text.endsWith(")") ? text.substring(1, text.length() - 1) : text;
  }

  private static Optional<String> acquired(
      final SyntaxNode child,
      final Map<String,
      FieldAccessScan.Field> fields
  ) {
    return lockKey(ACQUIRE.matcher(SyntaxWalk.text(child)), fields);
  }

  private static Optional<String> lockKey(
      final Matcher call,
      final Map<String,
      FieldAccessScan.Field> fields
  ) {
    if (!call.find()) {
      return Optional.empty();
    }
    final FieldAccessScan.Field field = fields.get(call.group(1));
    final boolean write = call.group(2) != null;
    final boolean known =
        field != null
            && (write ? field.type().endsWith(READ_WRITE_SUFFIX) : field.type().endsWith(
                LOCK_SUFFIX
            ));
    return known ? Optional.of(call.group(1) + (write ? WRITE_LOCK : "")) : Optional.empty();
  }

  /** Tells whether the statement is {@code key.unlock();} or a try that unlocks in its finally. */
  private static boolean releases(final SyntaxNode child, final String key) {
    final String text = SyntaxWalk.text(child);
    final String unlock = key + ".unlock();";
    final String plain = text.startsWith("this.") ? text.substring("this.".length()) : text;
    final int afterFinally = text.indexOf(FINALLY);
    return plain.equals(unlock)
        || text.startsWith("try")
        && afterFinally >= 0
        && text.substring(afterFinally).contains(unlock);
  }
}
