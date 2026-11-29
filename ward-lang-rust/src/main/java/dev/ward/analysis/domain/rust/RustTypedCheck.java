package dev.ward.analysis.domain.rust;

import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * A check whose decision rests on a type, which Rust has no resolver for: it reads the type that
 * the source states, see {@link RustReceiverTypes}, {@link RustLocalTypes} and {@link
 * RustReturnTypes}, and reports nothing where the file does not state it.
 */
abstract class RustTypedCheck implements RuleCheck {
  private static final String SELF = "self";

  private final String message;

  RustTypedCheck(final String message) {
    this.message = message;
  }

  /** The impl or trait around a node, its function, and the typed locals of that function. */
  record Context(String owner, String function, Map<String, String> locals) {}

  /** The receiver of a call: its classified type, the type text the source wrote, and where. */
  record Receiver(String type, String written, String function) {}

  /** What a check may ask about the place of the node it inspects. */
  static final class Scope {
    private final SyntaxNode root;
    private final RustReceiverTypes types;
    private final RustReturnTypes returns;
    private final Context context;

    Scope(
        final SyntaxNode root,
        final RustReceiverTypes types,
        final RustReturnTypes returns,
        final Context context
    ) {
      this.root = root;
      this.types = types;
      this.returns = returns;
      this.context = context;
    }

    SyntaxNode root() {
      return root;
    }

    /** The receiver {@code head} followed by the field {@code path} (empty or {@code .a.b}). */
    Receiver receiver(final String head, final String path) {
      if (SELF.equals(head)) {
        final String type =
            path.isEmpty() ? context.owner() : types.fieldType(context.owner(), path.substring(1));
        return new Receiver(returns.aliased(type), RustTypeNames.UNKNOWN, context.function());
      }
      final String written = path.isEmpty() ? context.locals().get(head) : null;
      if (written == null) {
        return new Receiver(RustTypeNames.UNKNOWN, RustTypeNames.UNKNOWN, context.function());
      }
      return new Receiver(
          returns.aliased(RustTypeNames.classify(written)),
          written,
          context.function()
      );
    }
  }

  /** The span to report for {@code node}, or null when it is not reported. */
  abstract Span target(SyntaxNode node, Scope scope);

  @Override
  public final List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    final Set<Span> seen = new HashSet<>();
    final RustReceiverTypes types = new RustReceiverTypes(root);
    final RustReturnTypes returns = new RustReturnTypes(root);
    final BiConsumer<SyntaxNode, Context> visit = (node, context) -> {
      final Span span = target(node, new Scope(root, types, returns, context));
      if (span != null && seen.add(span)) {
        found.add(new RuleMatch(span, message, List.of()));
      }
    };
    walk(root, new Context("", "", Map.of()), visit, returns);
    return found;
  }

  private void walk(
      final SyntaxNode node,
      final Context outer,
      final BiConsumer<SyntaxNode,
      Context> visit,
      final RustReturnTypes returns
  ) {
    final Context context = enter(node, outer, returns);
    visit.accept(node, context);
    node.children().forEach(child -> walk(child, context, visit, returns));
  }

  private static Context enter(
      final SyntaxNode node,
      final Context outer,
      final RustReturnTypes returns
  ) {
    if (RustTypeNames.isImpl(node)) {
      return new Context(RustTypeNames.implType(node), outer.function(), outer.locals());
    }
    if (RustKinds.FUNCTION.equals(node.kind())) {
      final SyntaxNode name = RustTrees.child(node, RustKinds.IDENTIFIER);
      return new Context(
          outer.owner(),
          name == null ? "" : RustTrees.name(name),
          RustLocalTypes.of(node, outer.owner(), returns)
      );
    }
    return outer;
  }
}
