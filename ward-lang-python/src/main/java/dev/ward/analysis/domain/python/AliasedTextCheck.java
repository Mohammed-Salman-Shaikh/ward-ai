package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.check.RuleCheck;
import java.util.ArrayList;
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
  private static final String CLASSDEF = "classdef";
  private static final String SCHEMA_EDITOR = "SchemaEditor";
  private static final Pattern SELF_QUOTE = Pattern.compile("(?<![\\w.])self\\.quote_name\\(");
  private static final String EDITOR_QUOTE = "schema_editor.quote_name(";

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
    final Map<String, String> imports = PythonImportAliases.of(root);
    final List<Candidate> candidates = new ArrayList<>();
    collect(root, new Scope(PythonCalleeAliases.of(root), Map.of(), false), imports, candidates);
    return candidates.stream()
        .filter(c -> text.matcher(resolved(c.node(), c.scope(), imports)).find())
        .map(c -> new RuleMatch(c.node().span(), message))
        .toList();
  }

  /**
   * What a scope fixes: the callee aliases, the locals bound once to a quoted value, and whether
   * the scope is in a schema editor, whose {@code self.quote_name} quotes.
   */
  record Scope(Map<String, String> aliases, Map<String, String> locals, boolean editor) {}

  /** A node to read, with the scope that holds it. */
  private record Candidate(SyntaxNode node, Scope scope) {}

  private void collect(
      final SyntaxNode node,
      final Scope scope,
      final Map<String,
      String> imports,
      final List<Candidate> out
  ) {
    if (kinds.contains(node.kind())) {
      out.add(new Candidate(node, scope));
    }
    final Scope inner = inner(node, scope, imports);
    node.children().forEach(child -> collect(child, inner, imports, out));
  }

  private static Scope inner(
      final SyntaxNode node,
      final Scope scope,
      final Map<String,
      String> imports
  ) {
    if (FUNCDEF.equals(node.kind())) {
      return enter(node, scope, imports);
    }
    return CLASSDEF.equals(node.kind())
        ? new Scope(scope.aliases(), Map.of(), isSchemaEditor(node))
        : scope;
  }

  private static boolean isSchemaEditor(final SyntaxNode definition) {
    return PythonClassBases.baseTexts(definition).stream()
        .anyMatch(base -> base.substring(base.lastIndexOf(MEMBER) + 1).endsWith(SCHEMA_EDITOR));
  }

  private static Scope enter(
      final SyntaxNode function,
      final Scope outer,
      final Map<String,
      String> imports
  ) {
    final Map<String, String> aliases = PythonCalleeAliases.inner(function, outer.aliases());
    return new Scope(
        aliases,
        PythonSanitizedLocals.of(function, aliases, imports, outer.editor()),
        outer.editor()
    );
  }

  static String resolved(
      final SyntaxNode node,
      final Scope scope,
      final Map<String,
      String> imports
  ) {
    final List<SyntaxNode> tokens = PythonSyntax.tokens(node);
    final Map<SyntaxNode, String> joins =
        PythonQuotedJoins.replacements(
            node,
            scope.locals(),
            PythonSanitizedLocals.QUOTED_DICT,
            PythonSanitizedLocals.QUOTED
        );
    final StringBuilder out = new StringBuilder();
    for (int index = 0; index < tokens.size(); index++) {
      final String joined = joins.get(tokens.get(index));
      out.append(joined == null ? token(tokens, index, scope, imports) : joined);
    }
    final String text = out.toString();
    return scope.editor() ? SELF_QUOTE.matcher(text).replaceAll(EDITOR_QUOTE) : text;
  }

  private static String token(
      final List<SyntaxNode> tokens,
      final int index,
      final Scope scope,
      final Map<String,
      String> imports
  ) {
    final String word = PythonSyntax.text(tokens.get(index));
    if (PythonFStrings.isFString(word)) {
      return inFString(word, scope, imports);
    }
    final boolean called =
        index + 1 < tokens.size() && OPEN_CALL.equals(PythonSyntax.text(tokens.get(index + 1)));
    final boolean member = index > 0 && MEMBER.equals(PythonSyntax.text(tokens.get(index - 1)));
    if (member) {
      return word;
    }
    return called ? callee(word, scope.aliases(), imports) : scope.locals().getOrDefault(
        word,
        word
    );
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
      final Scope scope,
      final Map<String,
      String> imports
  ) {
    String out = literal;
    for (final String name : scope.aliases().keySet()) {
      final String real = callee(name, scope.aliases(), imports);
      out = out.replace(FIELD + name + OPEN_CALL, FIELD + real + OPEN_CALL);
    }
    for (final Map.Entry<String, String> local : scope.locals().entrySet()) {
      out = out.replace(FIELD + local.getKey() + "}", FIELD + local.getValue() + "}");
    }
    return out;
  }
}
