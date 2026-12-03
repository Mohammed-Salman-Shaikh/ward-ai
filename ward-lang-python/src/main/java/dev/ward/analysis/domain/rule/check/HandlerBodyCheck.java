package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SourceUnit;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.python.PythonImportAliases;
import dev.ward.analysis.domain.rule.FlowView;
import dev.ward.analysis.domain.rule.RuleMatch;
import dev.ward.analysis.domain.rule.ScopeView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reports an {@code except} clause whose body text matches a pattern, like Ruff {@code S112} (a
 * body that is only {@code continue}) and {@code SIM105} (only {@code pass}, in a {@code try} of
 * one statement and one handler). With {@code unlessLater} the exception classes that the other
 * modules of the project declare are read through the scopes of the unit, when the rule runs with
 * the capability that gives them.
 */
public final class HandlerBodyCheck implements RuleCheck {
  private static final Set<String> KINDS = Set.of("try_stmt");
  private static final String EXCEPT_CLAUSE = "except_clause";
  private static final int BODY_OFFSET = 2;

  private final Pattern body;
  private final boolean sole;
  private final boolean unlessLater;
  private final String message;

  /**
   * Creates the check.
   *
   * @param body the pattern the handler body's text must match
   * @param sole whether the {@code try} must hold one statement and one handler, with no else or
   *     finally
   * @param message the message of each finding
   */
  public HandlerBodyCheck(final Pattern body, final boolean sole, final String message) {
    this(body, sole, false, message);
  }

  /**
   * Creates the check.
   *
   * @param body the pattern the handler body's text must match
   * @param sole whether the {@code try} must hold one statement and one handler, with no else or
   *     finally
   * @param unlessLater whether a handler whose types a later handler catches is left out
   * @param message the message of each finding
   */
  public HandlerBodyCheck(
      final Pattern body,
      final boolean sole,
      final boolean unlessLater,
      final String message
  ) {
    this.body = Objects.requireNonNull(body, "body");
    this.sole = sole;
    this.unlessLater = unlessLater;
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    return run(root, Map.of(), Map.of());
  }

  @Override
  public List<RuleMatch> matches(
      final SyntaxNode root,
      final FlowView flow,
      final ScopeView scopes,
      final SourceUnit unit
  ) {
    final Map<String, List<String>> project =
        unlessLater ? scopes.analysis().projectClassBases() : Map.of();
    return run(
        root,
        project.isEmpty() ? Map.of() : PythonImportAliases.of(root, unit.path()),
        project
    );
  }

  private List<RuleMatch> run(
      final SyntaxNode root,
      final Map<String,
      String> imports,
      final Map<String,
      List<String>> project
  ) {
    final List<RuleMatch> found = new ArrayList<>();
    final ExceptionScope scope =
        unlessLater
            ? ExceptionScope.of(root, imports, project)
            : ExceptionScope.local(Map.of());
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, KINDS)) {
      final SyntaxNode attempt = visit.node();
      if (!sole || single(attempt)) {
        handlers(attempt, scope, found);
      }
    }
    return List.copyOf(found);
  }

  private void handlers(
      final SyntaxNode attempt,
      final ExceptionScope scope,
      final List<RuleMatch> found
  ) {
    final List<SyntaxNode> children = attempt.children();
    for (int index = 0; index + BODY_OFFSET < children.size(); index++) {
      final SyntaxNode clause = children.get(index);
      if (EXCEPT_CLAUSE.equals(clause.kind())
          && body.matcher(SyntaxWalk.text(children.get(index + BODY_OFFSET)).strip()).matches()
          && !(unlessLater && caughtLater(children, index, scope))) {
        found.add(new RuleMatch(clause.span(), message));
      }
    }
  }

  private static boolean caughtLater(
      final List<SyntaxNode> children,
      final int index,
      final ExceptionScope scope
  ) {
    final List<String> later =
        children.subList(index + 1, children.size()).stream()
            .filter(c -> EXCEPT_CLAUSE.equals(c.kind()))
            .map(SyntaxWalk::spacedText)
            .toList();
    return PythonExceptionTypes.caughtByLater(
        SyntaxWalk.spacedText(children.get(index)),
        later,
        scope
    );
  }

  private static boolean single(final SyntaxNode attempt) {
    final long clauses =
        attempt.children().stream().filter(c -> EXCEPT_CLAUSE.equals(c.kind())).count();
    return clauses == 1
        && !StatementShapes.hasKeyword(attempt, "else")
        && !StatementShapes.hasKeyword(attempt, "finally")
        && StatementShapes.statements(StatementShapes.blocks(attempt).get(0)).size() == 1;
  }
}
