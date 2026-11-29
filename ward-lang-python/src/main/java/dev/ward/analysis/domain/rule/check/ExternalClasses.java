package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.rule.ScopeView;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** The classes a module imports from other modules of the project, read from their summaries. */
final class ExternalClasses {
  private static final String CLASS = "class";

  private ExternalClasses() {}

  /**
   * The imported classes that a summary describes, by the name the module binds, with the methods
   * they inherit. A class without detail is left out, so a subclass of it stays unknown.
   */
  static Map<String, PythonClassModel.ClassInfo> of(final ScopeView view) {
    final Map<String, PythonClassModel.ClassInfo> classes = new TreeMap<>();
    view.imports()
        .forEach(
            (binding, resolved) ->
                resolved
                    .declaration()
                    .filter(symbol -> CLASS.equals(symbol.kind()))
                    .flatMap(symbol -> PythonClassDetails.methods(symbol.detail()))
                    .ifPresent(
                        methods ->
                            classes.put(
                                binding.name(),
                                new PythonClassModel.ClassInfo(
                                    binding.name(),
                                    null,
                                    List.of(),
                                    false,
                                    methods,
                                    Set.of()
                                )
                            )
                    )
        );
    return classes;
  }
}
