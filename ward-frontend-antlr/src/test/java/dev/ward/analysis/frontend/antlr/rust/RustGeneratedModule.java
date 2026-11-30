package dev.ward.analysis.frontend.antlr.rust;

import java.util.ArrayList;
import java.util.List;

/**
 * A Rust module written for the parse budget of #919: handler functions with loops, matches,
 * closures, macros and generic types, and one function of nested blocks.
 */
final class RustGeneratedModule {
  /** The nesting of the generated function; each level is a block inside the one around it. */
  private static final int DEPTH = 12;

  /** The number of generated handler functions, about 1,500 lines like a large source file. */
  private static final int HANDLERS = 60;

  private RustGeneratedModule() {}

  /** Returns the source of the module. */
  static String source() {
    final List<String> lines = new ArrayList<>();
    lines.add("use std::collections::HashMap;");
    for (int index = 0; index < HANDLERS; index++) {
      lines.addAll(handler(index));
    }
    lines.add("pub fn nested(input: &Request, limit: usize) -> usize {");
    lines.add("    let mut total: usize = 0;");
    for (int level = 0; level < DEPTH; level++) {
      lines.add("    if input.depth() > " + level + " {");
      lines.add("        total += input.items.iter().map(|item| item.len()).sum::<usize>();");
    }
    lines.add("    println!(\"{}\", total);");
    for (int level = 0; level < DEPTH; level++) {
      lines.add("    }");
    }
    lines.add("    total");
    lines.add("}");
    return String.join("\n", lines) + "\n";
  }

  private static List<String> handler(final int index) {
    return List.of(
        "pub fn handler" + index + "(input: &Request, limit: usize) -> Result<Vec<String>, E> {",
        "    let mut out: Vec<String> = Vec::with_capacity(limit);",
        "    let mut seen: HashMap<String, usize> = HashMap::new();",
        "    for item in input.items.iter().filter(|item| item.enabled) {",
        "        match item.kind {",
        "            Kind::Text => {",
        "                if item.len() > limit {",
        "                    out.push(format!(\"{}:{}\", item.name, item.len()));",
        "                } else {",
        "                    let values = item.values.iter().map(|v| v.to_string());",
        "                    out.extend(values.collect::<Vec<_>>());",
        "                }",
        "            }",
        "            Kind::Number(n) => out.push(n.to_string()),",
        "            _ => {}",
        "        }",
        "        *seen.entry(item.name.clone()).or_insert(0) += 1;",
        "    }",
        "    assert!(out.len() <= limit, \"too many\");",
        "    let flag = if seen.is_empty() { 0 } else { seen.len() };",
        "    println!(\"{} {}\", out.len(), flag);",
        "    Ok(out)",
        "}"
    );
  }
}
