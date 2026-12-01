package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import dev.ward.analysis.domain.python.PythonProjectClasses;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What a file knows about the exception classes it names: the classes it declares, its imports, and
 * the classes of the other modules of the project. A name is read as the dotted name of the project
 * class it imports, with a re-export followed, and as its last segment otherwise, so a library
 * class is compared by name as before. A class of the project is never taken for another of the
 * same last name.
 */
final class ExceptionScope {
  private final Map<String, List<String>> local;
  private final Map<String, String> imports;
  private final Map<String, List<String>> project;

  private ExceptionScope(
      final Map<String,
      List<String>> local,
      final Map<String,
      String> imports,
      final Map<String,
      List<String>> project
  ) {
    this.local = Map.copyOf(local);
    this.imports = Map.copyOf(imports);
    this.project = Map.copyOf(project);
  }

  /** The scope of a file that imports nothing from the project and declares {@code local}. */
  static ExceptionScope local(final Map<String, List<String>> local) {
    return new ExceptionScope(local, Map.of(), Map.of());
  }

  /** The scope of the file {@code root}, with its imports and the classes of the project. */
  static ExceptionScope of(
      final SyntaxNode root,
      final Map<String,
      String> imports,
      final Map<String,
      List<String>> project
  ) {
    final ExceptionScope names = new ExceptionScope(Map.of(), imports, project);
    return new ExceptionScope(PythonExceptionTypes.localClasses(root, names::id), imports, project);
  }

  /** The type that {@code name}, as an {@code except} clause writes it, stands for. */
  String id(final String name) {
    final Optional<String> imported = PythonProjectClasses.qualify(name, imports);
    return imported.isPresent() && PythonProjectClasses.declares(project, imported.get())
        ? PythonProjectClasses.canonical(project, imported.get())
        : PythonExceptionTable.canonical(PythonExceptionTypes.simple(name));
  }

  /** The class that {@code type} names, once a re-export of the project is followed. */
  String canonical(final String type) {
    return PythonProjectClasses.canonical(project, type);
  }

  /** The bases of {@code type}: from this file, from the project, or from the tables. */
  List<String> basesOf(final String type) {
    if (local.containsKey(type)) {
      return local.get(type);
    }
    return PythonProjectClasses.declares(project, type)
        ? PythonProjectClasses.basesOf(project, type)
        : PythonExceptionTable.parentsOf(PythonExceptionTypes.simple(type));
  }
}
