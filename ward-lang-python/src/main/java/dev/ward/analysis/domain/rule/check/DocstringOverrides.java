package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tells whether a Python method overrides a method of a base class of its module or of one the
 * module imports from another module of the project, for {@link PythonDocstringCheck}.
 */
final class DocstringOverrides {
  private static final int NAME_INDEX = 1;

  private DocstringOverrides() {}

  /** Whether {@code function} overrides a method of a base class the module or project holds. */
  static boolean overrides(
      final SyntaxNode function,
      final List<SyntaxNode> ancestors,
      final Map<String,
      ClassIndex.Info> classes,
      final Map<String,
      PythonClassModel.ClassInfo> imported
  ) {
    final String owner = ClassIndex.enclosingClass(ancestors);
    final ClassIndex.Info info = classes.get(owner);
    final String name = SyntaxWalk.text(SyntaxWalk.leaves(function).get(NAME_INDEX));
    return info != null && inheritsMember(info, name, classes, imported, new HashSet<>());
  }

  private static boolean inheritsMember(
      final ClassIndex.Info info,
      final String member,
      final Map<String,
      ClassIndex.Info> classes,
      final Map<String,
      PythonClassModel.ClassInfo> imported,
      final Set<String> seen
  ) {
    for (final String base : info.bases()) {
      final String simple = base.replaceAll("\\[.*", "").replaceAll(".*\\.", "").strip();
      final ClassIndex.Info parent = classes.get(simple);
      if (parent == null
          ? base.equals(simple) && importedMember(imported, simple, member)
          : seen.add(simple)
              && (parent.members().contains(member)
                  || inheritsMember(parent, member, classes, imported, seen))) {
        return true;
      }
    }
    return false;
  }

  private static boolean importedMember(
      final Map<String,
      PythonClassModel.ClassInfo> imported,
      final String name,
      final String member
  ) {
    final PythonClassModel.ClassInfo base = imported.get(name);
    return base != null && base.methods().containsKey(member);
  }
}
