package dev.ward.analysis.domain.rule.check;

import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The text that a file's summary keeps for each of its top-level classes, so a class check in
 * another file can read the methods that class inherits. It lists every method of the class and of
 * its ancestors, the nearest definition of each name, one per line as {@code name}, decorators and
 * the parameter list, separated by tabs. A class with an ancestor the module does not hold has no
 * detail, and neither does a class whose ancestors have no consistent order.
 */
public final class PythonClassDetails {
  private static final String HEADER = "ok";
  private static final String LINE = "\n";
  private static final String FIELD = "\t";
  private static final Pattern BREAKS = Pattern.compile("[\\t\\r\\n]");
  private static final Pattern SPACE = Pattern.compile("\\s");
  private static final String NO_PARAMETERS = "()";
  private static final int FIELDS = 3;

  private PythonClassDetails() {}

  /** The detail of each top-level class of the module {@code root}, by class name. */
  public static Map<String, String> of(final SyntaxNode root) {
    final PythonClassModel model = PythonClassModel.of(root);
    final Map<String, String> details = new TreeMap<>();
    model.classes().keySet().forEach(name -> details.put(name, detail(model, name)));
    return details;
  }

  private static String detail(final PythonClassModel model, final String name) {
    final PythonClassModel.Order order = model.order(name);
    if (order.status() != PythonClassModel.Status.KNOWN) {
      return "";
    }
    final Map<String, PythonClassModel.Method> methods = new TreeMap<>();
    for (final String ancestor : order.names()) {
      final PythonClassModel.ClassInfo info = model.classes().get(ancestor);
      if (info != null) {
        info.methods().forEach(methods::putIfAbsent);
      }
    }
    final List<String> lines = new ArrayList<>(List.of(HEADER));
    methods.values().forEach(method -> lines.add(line(method)));
    return String.join(LINE, lines);
  }

  private static String line(final PythonClassModel.Method method) {
    final String parameters =
        FunctionBodies.child(method.node(), SyntaxKinds.PARAMETERS)
            .map(SyntaxWalk::text)
            .orElse(NO_PARAMETERS);
    return String.join(
        FIELD,
        method.name(),
        SPACE.matcher(method.decorators()).replaceAll(""),
        BREAKS.matcher(parameters).replaceAll(" ")
    );
  }

  /** The methods that {@code detail} lists, or empty when the class has no detail. */
  static Optional<Map<String, PythonClassModel.Method>> methods(final String detail) {
    final String[] lines = detail.split(LINE);
    if (lines.length == 0 || !HEADER.equals(lines[0])) {
      return Optional.empty();
    }
    final Map<String, PythonClassModel.Method> methods =
        Arrays.stream(lines, 1, lines.length)
            .map(line -> line.split(FIELD, FIELDS))
            .filter(fields -> fields.length == FIELDS)
            .collect(
                Collectors.toMap(
                    fields -> fields[0],
                    PythonClassDetails::method,
                    (earlier, later) -> later,
                    HashMap::new
                )
            );
    return Optional.of(methods);
  }

  private static PythonClassModel.Method method(final String... fields) {
    return new PythonClassModel.Method(
        fields[0],
        null,
        fields[1],
        MethodSignature.parse(fields[2])
    );
  }
}
