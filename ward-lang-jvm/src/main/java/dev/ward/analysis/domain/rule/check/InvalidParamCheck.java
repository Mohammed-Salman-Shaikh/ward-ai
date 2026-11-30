package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reports each {@code @param} tag in the Javadoc of a method or constructor that names something
 * that is not one of its parameters, as Error Prone's InvalidParam does. A tag for a type
 * parameter, such as {@code @param <T>}, is left alone. Unlike {@link JavadocMethodTagsCheck}, it
 * also reads the Javadoc of an overriding method and reports nothing about missing tags.
 */
public final class InvalidParamCheck implements UnitCheck {
  private static final Set<String> MODIFIER_KINDS =
      Set.of("modifier", "classOrInterfaceModifier", "variableModifier", "annotation");
  private static final Set<String> METHODS = Set.of("methodDeclaration", "constructorDeclaration");
  private static final String PARAM = "@param";
  private static final String TYPE_PARAMETER = "<";

  private final String message;

  /**
   * Creates the check.
   *
   * @param message the message; {@code {value}} is the name in the tag
   */
  public InvalidParamCheck(final String message) {
    this.message = Objects.requireNonNull(message, "message");
  }

  @Override
  public List<RuleMatch> check(final SyntaxNode root, final SourceFile file) {
    final List<RuleMatch> matches = new ArrayList<>();
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, METHODS)) {
      final Optional<SyntaxNode> comment =
          Declaration.of(visit, MODIFIER_KINDS).previousSibling().filter(JavadocTags::isJavadoc);
      comment.ifPresent(javadoc -> checkTags(visit.node(), javadoc, matches));
    }
    return List.copyOf(matches);
  }

  private void checkTags(
      final SyntaxNode method,
      final SyntaxNode comment,
      final List<RuleMatch> matches
  ) {
    final List<String> parameters = JavadocMethodTagsCheck.parameterNames(method);
    for (final JavadocTags.Tag tag : JavadocTags.tags(comment)) {
      final String named = JavadocMethodTagsCheck.firstWord(tag.description());
      if (PARAM.equals(tag.name())
          && !tag.description().startsWith(TYPE_PARAMETER)
          && !parameters.contains(named)) {
        matches.add(CheckSupport.at(tag.span(), CheckSupport.fill(message, named, "")));
      }
    }
  }
}
