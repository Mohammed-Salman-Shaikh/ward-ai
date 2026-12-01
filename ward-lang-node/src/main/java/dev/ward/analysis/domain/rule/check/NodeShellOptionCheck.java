package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.rule.RuleMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reports a {@code shell} property whose value is {@code true} or a path, when its object is an
 * argument of a call that starts a process (the {@code child_process} functions and {@code execa}),
 * directly or through a variable that is handed to such a call. A file that imports neither module
 * has no such call, and a {@code shell} key of any other object is not a process option.
 */
public final class NodeShellOptionCheck implements RuleCheck {
  private static final Pattern SHELL =
      Pattern.compile("^shell:(?:true|[\"'`][^\"'`]+[\"'`])$");
  private static final Pattern MODULE =
      Pattern.compile("[\"'](?:node:)?child_process[\"']|[\"']execa[\"']");
  private static final Pattern PROCESS_CALL =
      Pattern.compile(
          "^(?:[\\w$]+\\.)*(?:spawn|spawnSync|exec|execSync|execFile|execFileSync|fork|execa|"
              + "execaSync|execaNode|execaCommand|execaCommandSync)\\("
      );
  private static final Pattern NAME = Pattern.compile("^[\\w$]+");
  private static final String PROPERTY = "propertyAssignment";
  private static final String ARGUMENTS = "arguments";
  private static final String DECLARATION = "variableDeclaration";
  private static final Set<String> WRAPPERS = Set.of(
      "objectLiteral",
      "singleExpression",
      "argument",
      "argumentList"
  );

  private final String message;

  /** Creates the check; {@code message} is that of each finding. */
  public NodeShellOptionCheck(final String message) {
    this.message = message;
  }

  @Override
  public List<RuleMatch> matches(final SyntaxNode root) {
    final List<RuleMatch> found = new ArrayList<>();
    if (!MODULE.matcher(SyntaxWalk.text(root)).find()) {
      return found;
    }
    for (final SyntaxWalk.Visit visit : SyntaxWalk.visits(root, Set.of(PROPERTY))) {
      if (SHELL.matcher(SyntaxWalk.text(visit.node())).matches() && isProcessOption(root, visit)) {
        found.add(CheckSupport.at(visit.node().span(), message));
      }
    }
    return found;
  }

  private static boolean isProcessOption(final SyntaxNode root, final SyntaxWalk.Visit visit) {
    final List<SyntaxNode> up = visit.ancestors().reversed();
    final Optional<Integer> stop = firstNonWrapper(up);
    if (stop.isEmpty()) {
      return false;
    }
    final SyntaxNode owner = up.get(stop.get());
    if (ARGUMENTS.equals(owner.kind())) {
      return up.size() > stop.get() + 1 && isProcessCall(up.get(stop.get() + 1));
    }
    return DECLARATION.equals(owner.kind()) && handedToProcess(root, owner);
  }

  private static Optional<Integer> firstNonWrapper(final List<SyntaxNode> up) {
    for (int at = 0; at < up.size(); at++) {
      if (!WRAPPERS.contains(up.get(at).kind())) {
        return Optional.of(at);
      }
    }
    return Optional.empty();
  }

  private static boolean isProcessCall(final SyntaxNode node) {
    return PROCESS_CALL.matcher(SyntaxWalk.text(node)).find();
  }

  private static boolean handedToProcess(final SyntaxNode root, final SyntaxNode declaration) {
    final Matcher name = NAME.matcher(SyntaxWalk.text(declaration));
    if (!name.find()) {
      return false;
    }
    return SyntaxWalk.visits(root, Set.of("singleExpression")).stream()
        .map(SyntaxWalk.Visit::node)
        .filter(NodeShellOptionCheck::isProcessCall)
        .anyMatch(call -> hasArgument(call, name.group()));
  }

  private static boolean hasArgument(final SyntaxNode call, final String name) {
    return call.children().stream()
        .filter(child -> ARGUMENTS.equals(child.kind()))
        .flatMap(arguments -> arguments.children().stream())
        .flatMap(
            child -> "argumentList".equals(child.kind()) ? child.children().stream() : Stream.of(
                child
            )
        )
        .anyMatch(argument -> name.equals(SyntaxWalk.text(argument)));
  }
}
