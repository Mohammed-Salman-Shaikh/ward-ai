package dev.ward.application.gate;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Language;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** The Python project and the harness that the exception gate tests of #962 share. */
final class PythonExceptionsProject {
  static final String PACKAGE = "app/__init__.py";
  static final String ERRORS = "app/errors.py";
  static final String HANDLERS = "app/handlers.py";
  static final String BOTH = "from app.errors import AppError, NotFound";
  static final String NOT_FOUND = "NotFound";
  static final String APP_ERROR = "AppError";
  static final String HIERARCHY =
      "class AppError(Exception):\n    pass\n\n\n"
          + "class NotFound(AppError):\n    pass\n\n\n"
          + "class Unrelated(Exception):\n    pass\n";
  private static final String RULE = "ward:python/try-except-raise";
  private static final String BODY =
      "\n\ndef run(work):\n"
          + "    try:\n"
          + "        work()\n"
          + "    except FIRST:\n"
          + "        raise\n"
          + "    except SECOND:\n"
          + "        pass\n";
  private static final int LINES_BEFORE_HANDLER = 5;

  private final NoReturnHarness harness;

  PythonExceptionsProject(final Path root) {
    this.harness = new NoReturnHarness(root, RULE, Language.PYTHON, BuildTool.UV);
  }

  void write(final String path, final String text) throws IOException {
    harness.write(path, text);
  }

  static String handler(final String imports, final String first, final String second) {
    return imports + BODY.replace("FIRST", first).replace("SECOND", second);
  }

  static String findingOf(final String path, final String imports) {
    return path + ":" + (imports.split("\n").length + LINES_BEFORE_HANDLER);
  }

  void project(final String imports, final String first, final String second) throws IOException {
    write(PACKAGE, "");
    write(ERRORS, HIERARCHY);
    write(HANDLERS, handler(imports, first, second));
  }

  List<String> findings() {
    return harness.findings();
  }
}
