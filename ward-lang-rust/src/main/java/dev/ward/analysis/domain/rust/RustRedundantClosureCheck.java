package dev.ward.analysis.domain.rust;

import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports a closure that only passes its argument to a function of the file when the argument
 * has the type that the function takes, so that the function itself can be passed. The type of the
 * argument is one the source states, a closure parameter annotation or the item of an {@code
 * iter} or {@code into_iter} over a typed collection; an argument that would coerce (a {@code
 * &&str} into a {@code &str}), or whose type the file does not state, is left alone.
 */
public final class RustRedundantClosureCheck extends RustTypedCheck {
  private static final String CALLEE = "([A-Za-z_]\\w*)";
  private static final Pattern ANNOTATED =
      Pattern.compile("^\\|(\\w+):([^|]+)\\|" + CALLEE + "\\(\\1\\)$");
  private static final Pattern ITEM =
      Pattern.compile(
          "^([A-Za-z_]\\w*)\\.(iter|into_iter)\\(\\)\\."
              + "(?:map|for_each|filter_map|flat_map|any|all)\\(\\|(\\w+)\\|"
              + CALLEE
              + "\\(\\3\\)\\)$"
      );
  private static final String CLOSURE = "closureExpression";
  /** The group of the callee in {@link #ANNOTATED}. */
  private static final int ANNOTATED_CALLEE = 3;
  /** The group of the callee in {@link #ITEM}. */
  private static final int ITEM_CALLEE = 4;
  private static final String REFERENCE = "&";
  private static final String MUTABLE_REFERENCE = "&mut";
  private static final String INTO_ITER = "into_iter";

  /** Creates the check with the message of each finding. */
  public RustRedundantClosureCheck(final String message) {
    super(message);
  }

  @Override
  Span target(final SyntaxNode node, final Scope scope) {
    if (!RustKinds.EXPRESSION.equals(node.kind())) {
      return null;
    }
    final String text = RustTrees.text(node);
    final Matcher annotated = ANNOTATED.matcher(text);
    final Matcher item = ITEM.matcher(text);
    final String argument;
    final String callee;
    if (annotated.matches()) {
      argument = annotated.group(2);
      callee = annotated.group(ANNOTATED_CALLEE);
    } else if (item.matches()) {
      argument = itemType(item, scope);
      callee = item.group(ITEM_CALLEE);
    } else {
      return null;
    }
    final SyntaxNode closure = RustTrees.find(node, CLOSURE);
    final boolean same =
        closure != null
            && !argument.isEmpty()
            && argument.equals(freeFunctions(scope.root()).get(callee));
    return same ? closure.span() : null;
  }

  private static String itemType(final Matcher item, final Scope scope) {
    final String written = scope.receiver(item.group(1), "").written();
    final String element = RustTypeText.element(written);
    if (element.isEmpty() || written.startsWith(MUTABLE_REFERENCE)) {
      return RustTypeNames.UNKNOWN;
    }
    final boolean borrowed = !INTO_ITER.equals(item.group(2)) || written.startsWith(REFERENCE);
    return borrowed ? REFERENCE + element : element;
  }

  /** The type of the one parameter of each function of the file that is not a method. */
  private static Map<String, String> freeFunctions(final SyntaxNode root) {
    final Map<String, String> types = new HashMap<>();
    collect(root, types, new HashSet<>());
    return types;
  }

  private static void collect(
      final SyntaxNode node,
      final Map<String,
      String> types,
      final Set<String> names
  ) {
    if (RustTypeNames.isImpl(node) || "trait_".equals(node.kind())) {
      return;
    }
    if (RustKinds.FUNCTION.equals(node.kind())) {
      record(node, types, names);
    }
    node.children().forEach(child -> collect(child, types, names));
  }

  private static void record(
      final SyntaxNode function,
      final Map<String,
      String> types,
      final Set<String> names
  ) {
    final SyntaxNode name = RustTrees.child(function, RustKinds.IDENTIFIER);
    if (name == null) {
      return;
    }
    final String key = RustTrees.name(name);
    if (!names.add(key)) {
      types.remove(key);
      return;
    }
    final SyntaxNode parameters = RustTrees.child(function, "functionParameters");
    final List<SyntaxNode> params =
        parameters == null ? List.of() : RustTrees.children(parameters, "functionParam");
    final boolean single =
        params.size() == 1 && RustTrees.child(parameters, "selfParam") == null;
    final SyntaxNode pattern =
        single ? RustTrees.child(params.get(0), "functionParamPattern") : null;
    if (pattern != null) {
      types.put(key, RustTypeNames.declaredText(pattern));
    }
  }
}
