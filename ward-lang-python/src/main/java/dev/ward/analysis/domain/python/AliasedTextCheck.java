package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reports each node of the given kinds whose text matches a pattern, after a call of a name that
 * the file binds once to a dotted name, such as {@code qn = connection.ops.quote_name}, is read as
 * a call of that dotted name ({@link PythonCalleeAliases}). A name that an import binds, a member
 * ({@code x.qn(...)}) or a name bound in another way, or taken as a parameter by a function around the call, is read as
 * written.
 *
 * <p>shortcut: inside an f-string only a call that directly follows the opening brace is resolved;
 * upgrade when an f-string calls an alias in a longer expression.
 */
public final class AliasedTextCheck implements RuleCheck {
  private static final String OPEN_CALL = "(";
  private static final String MEMBER = ".";
  private static final String FIELD = "{";
  private static final String FUNCDEF = "funcdef";

  private final Set<String> kinds;
  private final Pattern text;
  private final String message;

  /**
   * Creates the check.
   *
   * @param kinds the node kinds to read
   * @param text the pattern that the resolved text of a node must contain
   * @param message the message of each finding
   */
  public AliasedTextCheck(final Set<String> kinds, final Pattern text, final String message) {
    this.kinds = Set.copyOf(Objects.requireNonNull(kinds, "kinds"));
    this.text = Objects.requireNonNull(text, "text");
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final Map<String, String> aliases = PythonCalleeAliases.of(root);
    final Map<String, String> imports = PythonImportAliases.of(root);
    final List<Candidate> candidates = new ArrayList<>();
    collect(root, Set.of(), candidates);
    return candidates.stream()
        .filter(
            c -> text.matcher(resolved(c.node(), without(aliases, c.shadowed()), imports)).find()
        )
        .map(c -> new RuleMatch(c.node().span(), message))
        .toList();
  }

  /** A node to read, with the parameter names of the functions around it, which shadow aliases. */
  private record Candidate(SyntaxNode node, Set<String> shadowed) {}

  private void collect(
      final SyntaxNode node,
      final Set<String> shadowed,
      final List<Candidate> out
  ) {
    if (kinds.contains(node.kind())) {
      out.add(new Candidate(node, shadowed));
    }
    final Set<String> inner = FUNCDEF.equals(node.kind()) ? withParameters(
        node,
        shadowed
    ) : shadowed;
    node.children().forEach(child -> collect(child, inner, out));
  }

  private static Set<String> withParameters(final SyntaxNode function, final Set<String> outer) {
    final Set<String> names = new HashSet<>(outer);
    PythonParameters.of(function, List.of()).accesses().forEach(a -> names.add(a.name()));
    return names;
  }

  private static Map<String, String> without(
      final Map<String,
      String> aliases,
      final Set<String> shadowed
  ) {
    if (shadowed.isEmpty()) {
      return aliases;
    }
    final Map<String, String> visible = new HashMap<>(aliases);
    visible.keySet().removeAll(shadowed);
    return visible;
  }

  private static String resolved(
      final SyntaxNode node,
      final Map<String,
      String> aliases,
      final Map<String,
      String> imports
  ) {
    final List<SyntaxNode> tokens = PythonSyntax.tokens(node);
    final StringBuilder out = new StringBuilder();
    for (int index = 0; index < tokens.size(); index++) {
      out.append(token(tokens, index, aliases, imports));
    }
    return out.toString();
  }

  private static String token(
      final List<SyntaxNode> tokens,
      final int index,
      final Map<String,
      String> aliases,
      final Map<String,
      String> imports
  ) {
    final String word = PythonSyntax.text(tokens.get(index));
    if (PythonFStrings.isFString(word)) {
      return inFString(word, aliases, imports);
    }
    final boolean called =
        index + 1 < tokens.size() && OPEN_CALL.equals(PythonSyntax.text(tokens.get(index + 1)));
    final boolean member = index > 0 && MEMBER.equals(PythonSyntax.text(tokens.get(index - 1)));
    return called && !member ? callee(word, aliases, imports) : word;
  }

  private static String callee(
      final String name,
      final Map<String,
      String> aliases,
      final Map<String,
      String> imports
  ) {
    final PythonCalleeAliases.Callee real =
        PythonCalleeAliases.resolve(new PythonCalleeAliases.Callee(name, ""), aliases, imports);
    return real.qualifier().isEmpty() ? name : real.qualifier() + MEMBER + real.name();
  }

  private static String inFString(
      final String literal,
      final Map<String,
      String> aliases,
      final Map<String,
      String> imports
  ) {
    String out = literal;
    for (final String name : aliases.keySet()) {
      final String real = callee(name, aliases, imports);
      out = out.replace(FIELD + name + OPEN_CALL, FIELD + real + OPEN_CALL);
    }
    return out;
  }
}
