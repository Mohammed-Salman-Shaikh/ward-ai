package dev.ward.analysis.domain.python;

import java.util.Map;
import java.util.Set;

/**
 * What the whole file says that a body needs: its imports, the collections it fixes, the {@code
 * module#} prefix of its body names (empty when the path is not a module name) and the functions
 * it defines at its top level, and the names that never return. A body named {@code a.b#f} is the
 * function {@code f} that a call through module {@code a.b} reaches.
 *
 * @param imports what the names bound by the imports of the file stand for
 * @param collections the names that the file binds once, to a collection the program fixes
 * @param owner the {@code module#} prefix of the body names, or empty
 * @param functions the names of the functions defined at the top level of the file
 * @param never the names that never return
 * @param aliases the names that the file binds once to a dotted name, such as {@code
 *     connection.ops.quote_name}, with that dotted name
 */
record PythonFileFacts(
    Map<String,
    String> imports,
    Set<String> collections,
    String owner,
    Set<String> functions,
    PythonNeverFacts never,
    Map<String,
    String> aliases
) {
  /** The dotted name of the module, or empty when the file has none. */
  String module() {
    return owner.isEmpty() ? "" : owner.substring(0, owner.length() - 1);
  }

  /** The facts for a body that can use only the given names as fixed collections and aliases. */
  PythonFileFacts with(final Set<String> usable, final Map<String, String> usableAliases) {
    return new PythonFileFacts(imports, usable, owner, functions, never, usableAliases);
  }

  /** The facts for a body whose calls of {@code names} also never return. */
  PythonFileFacts plusNever(final Set<String> names) {
    return new PythonFileFacts(
        imports,
        collections,
        owner,
        functions,
        never.plusLocal(names),
        aliases
    );
  }
}
