package dev.ward.application.gate;

import dev.ward.domain.project.BuildTool;
import dev.ward.domain.project.Language;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** The Python project and the harness that the import gate tests of #963 share. */
final class PythonImportsProject {
  static final String OUTCOMES = "pkg/outcomes.py";
  static final String CALLER = "pkg/a.py";
  static final String PACKAGE = "pkg/__init__.py";
  static final String APP = "app.py";
  static final String TEST = "tests/test_a.py";
  static final String BASE_FILE = "tests/base.py";
  static final String BAD = "fail(\"bad\")";
  static final String NEVER =
      "from typing import NoReturn\n\ndef fail(msg: str) -> NoReturn:\n    raise RuntimeError(msg)\n";
  static final String RETURNS = "def fail(msg: str) -> int:\n    return len(msg)\n";
  static final String BASE_CASE =
      "from unittest import TestCase\n\nclass Base(TestCase):\n    pass\n";
  static final String PLAIN_BASE = "class Base:\n    pass\n";
  static final String TEST_SHAPE =
      "\n\nclass T(Base):\n"
          + "    def test(self, kind):\n"
          + "        if kind == 1:\n"
          + "            value = 1\n"
          + "        else:\n"
          + "            self.fail(\"bad\")\n"
          + "        return value\n";
  static final String TEST_FINDING = TEST + ":9";
  private static final String RULE = "ward:python/possibly-used-before-assignment";
  private static final String SHAPE =
      "\n\ndef f(kind: int) -> int:\n"
          + "    if kind == 1:\n"
          + "        value = 1\n"
          + "    else:\n"
          + "        FAIL\n"
          + "    return value\n";

  private final NoReturnHarness harness;

  PythonImportsProject(final Path root) {
    this.harness = new NoReturnHarness(root, RULE, Language.PYTHON, BuildTool.UV);
  }

  void write(final String path, final String text) throws IOException {
    harness.write(path, text);
  }

  void callerIn(final String path, final String imports, final String call) throws IOException {
    write(path, imports + SHAPE.replace("FAIL", call));
  }

  void testCase(final String imports) throws IOException {
    write(TEST, imports + TEST_SHAPE);
  }

  List<String> findings() {
    return harness.findings();
  }

  static String findingOf(final String path) {
    return path + ":8";
  }
}
