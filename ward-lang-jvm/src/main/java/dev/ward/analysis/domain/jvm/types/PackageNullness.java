package dev.ward.analysis.domain.jvm.types;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Gives a class of another file the nullness scope of its package, which it does not repeat. */
final class PackageNullness {
  private static final List<String> SCOPES =
      List.of("org.jspecify.annotations.NullMarked", "org.jspecify.annotations.NullUnmarked");

  private PackageNullness() {}

  /** Adds the package's {@code @NullMarked} or {@code @NullUnmarked} to a class with neither. */
  static Map<String, JvmClass> inherit(
      final Map<String,
      JvmClass> declared,
      final List<String> packageAnnotations
  ) {
    final List<String> scopes = packageAnnotations.stream().filter(SCOPES::contains).toList();
    if (scopes.isEmpty()) {
      return declared;
    }
    final Map<String, JvmClass> result = new HashMap<>();
    declared.forEach((name, type) -> result.put(name, withScopes(type, scopes)));
    return result;
  }

  private static JvmClass withScopes(final JvmClass type, final List<String> scopes) {
    if (type.annotations().stream().anyMatch(SCOPES::contains)) {
      return type;
    }
    final List<String> annotations = new ArrayList<>(type.annotations());
    annotations.addAll(scopes);
    return new JvmClass(
        type.name(),
        type.kind(),
        type.access(),
        type.superclass(),
        type.interfaces(),
        type.typeParameters(),
        type.fields(),
        type.methods(),
        annotations,
        type.memberClasses(),
        type.sealed(),
        type.kotlin(),
        type.annotationValues()
    );
  }
}
