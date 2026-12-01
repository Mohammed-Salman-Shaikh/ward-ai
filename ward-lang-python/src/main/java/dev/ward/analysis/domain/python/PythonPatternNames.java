package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.AccessKind;
import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.ir.VariableAccess;
import java.util.List;

/**
 * Finds the accesses of the names in the patterns of a {@code case}: only a capture target binds a
 * name, the first name of a dotted path or of a class pattern is read, and a keyword is neither.
 */
final class PythonPatternNames {
  private static final String NAME = "name";
  private static final String CAPTURE = "pattern_capture_target";
  private static final String ATTR = "attr";
  private static final String CLASS = "class_pattern";
  private static final String KEYWORD = "keyword_pattern";
  private static final int KEYWORD_VALUE = 2;

  private final PythonNameAccesses names;

  PythonPatternNames(final PythonNameAccesses names) {
    this.names = names;
  }

  /** Records the reads and the writes of the names under {@code node}, in source order. */
  void accesses(final SyntaxNode node, final List<VariableAccess> out) {
    switch (node.kind()) {
      case CAPTURE -> names.writeNames(node, out);
      case ATTR -> readHead(node, out);
      case KEYWORD -> accesses(node.children().get(KEYWORD_VALUE), out);
      case CLASS -> classPattern(node, out);
      default -> children(node, out);
    }
  }

  private void classPattern(final SyntaxNode node, final List<VariableAccess> out) {
    readHead(node.children().get(0), out);
    for (final SyntaxNode child : node.children().subList(1, node.children().size())) {
      accesses(child, out);
    }
  }

  private void children(final SyntaxNode node, final List<VariableAccess> out) {
    for (final SyntaxNode child : node.children()) {
      accesses(child, out);
    }
  }

  /** Reads the first name of a dotted path, which is a lookup of a value, never a capture. */
  private void readHead(final SyntaxNode node, final List<VariableAccess> out) {
    SyntaxNode head = node;
    while (!NAME.equals(head.kind()) && !head.children().isEmpty()) {
      head = head.children().get(0);
    }
    if (NAME.equals(head.kind())) {
      names.add(head, AccessKind.READ, out);
    }
  }
}
