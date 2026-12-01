package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Reports a special method of a class whose parameters cannot take the arguments Python passes, like
 * pylint {@code unexpected-special-method-signature}. The count includes {@code self}; a default
 * value makes a parameter optional, {@code *args} takes any surplus and a keyword-only parameter
 * must have a default. A function outside a class, such as the module-level {@code __getattr__}
 * of PEP 562, is not a method and is not judged. In the message, {@code {method}} is the method
 * name.
 */
public final class SpecialMethodSignatureCheck implements RuleCheck {
  /** The arguments of a method that sets a value: self, the key and the value. */
  private static final int WITH_VALUE = 3;

  /** The arguments of an exit method: self and the three parts of the exception. */
  private static final int WITH_EXCEPTION = 4;

  private static final Map<String, Integer> ARGUMENTS = arguments();
  private static final Set<String> SCOPES = Set.of("funcdef", "classdef", "lambdef");
  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message of each finding
   */
  public SpecialMethodSignatureCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of("funcdef"))) {
      final String name = FunctionSignatures.functionName(visit.node());
      if (ARGUMENTS.containsKey(name)
          && inClass(visit.ancestors())
          && MethodSignature.of(visit.node())
              .filter(signature -> !accepts(signature, ARGUMENTS.get(name)))
              .isPresent()) {
        found.add(new RuleMatch(visit.node().span(), message.replace("{method}", name)));
      }
    }
    return List.copyOf(found);
  }

  private static boolean accepts(final MethodSignature signature, final int expected) {
    final long required =
        signature.positional().stream().filter(param -> !param.hasDefault()).count();
    final boolean keywordRequired =
        signature.keywordOnly().stream().anyMatch(param -> !param.hasDefault());
    return !keywordRequired
        && required <= expected
        && (signature.varargs() || expected <= signature.positional().size());
  }

  private static boolean inClass(final List<SyntaxNode> ancestors) {
    for (int index = ancestors.size() - 1; index >= 0; index--) {
      if (SCOPES.contains(ancestors.get(index).kind())) {
        return SyntaxKinds.CLASSDEF.equals(ancestors.get(index).kind());
      }
    }
    return false;
  }

  private static Map<String, Integer> arguments() {
    final Map<String, Integer> counts = new java.util.HashMap<>();
    put(counts, 1, "len", "bool", "hash", "str", "repr", "iter", "next", "index", "bytes", "enter");
    put(counts, 1, "aiter", "anext", "await", "reversed", "length_hint", "fspath");
    put(counts, 2, "getitem", "delitem", "contains", "eq", "ne", "lt", "le", "gt", "ge", "getattr");
    put(counts, 2, "getattribute", "delattr", "format", "delete", "instancecheck");
    put(counts, 2, "subclasscheck", "class_getitem");
    put(counts, WITH_VALUE, "setitem", "setattr", "set", "get", "set_name");
    put(counts, WITH_EXCEPTION, "exit", "aexit");
    return Map.copyOf(counts);
  }

  private static void put(
      final Map<String,
      Integer> counts,
      final int count,
      final String... names
  ) {
    for (final String name : names) {
      counts.put("__" + name + "__", count);
    }
  }
}
