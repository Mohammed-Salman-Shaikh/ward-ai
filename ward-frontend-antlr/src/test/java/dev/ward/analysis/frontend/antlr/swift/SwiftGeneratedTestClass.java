package dev.ward.analysis.frontend.antlr.swift;

import java.util.ArrayList;
import java.util.List;

/** A Swift test class written for the lookahead of #880. */
final class SwiftGeneratedTestClass {
  /** The generated test class has about this many lines, like the file of #880. */
  private static final int TEST_CLASS_LINES = 500;

  private SwiftGeneratedTestClass() {}

  /**
   * A test class of the shape of #880: observer properties with generic arguments, a {@code setUp}
   * that observes each of them, and tests that build their parameters with lens operators.
   */
  static String source(final int observers, final String extraLine) {
    final List<String> lines = new ArrayList<>();
    lines.add("import XCTest");
    lines.add("");
    lines.add("final class ViewModelTests: TestCase {");
    lines.add("  private let vm: ViewModelType = ViewModel()");
    for (int index = 0; index < observers; index++) {
      lines.add(observer(index));
    }
    lines.add("");
    lines.add("  override func setUp() {");
    lines.add("    super.setUp()");
    for (int index = 0; index < observers; index++) {
      lines.add("    self.vm.outputs.out" + index + ".observe(self.out" + index + ".observer)");
    }
    lines.add("  }");
    for (int test = 0; lines.size() < TEST_CLASS_LINES; test++) {
      lines.addAll(testMethod(test, observers, extraLine));
    }
    lines.add("}");
    return String.join("\n", lines) + "\n";
  }

  private static String observer(final int index) {
    final String type = index % 2 == 0 ? "Bool" : "[String]";
    return "  private let out" + index + " = TestObserver<" + type + ", Never>()";
  }

  private static List<String> testMethod(final int test, final int observers, final String extra) {
    final List<String> lines = new ArrayList<>();
    lines.add("");
    lines.add("  func testCase" + test + "() {");
    lines.add("    let params = .defaults |> Params.lens.flag" + test + " .~ true");
    if (!extra.isEmpty()) {
      lines.add(extra);
    }
    lines.add("    self.vm.inputs.configureWith(params: params)");
    lines.add("    self.vm.inputs.viewDidLoad()");
    lines.add("    self.out" + test % observers + ".assertValues([true])");
    lines.add("  }");
    return lines;
  }
}
