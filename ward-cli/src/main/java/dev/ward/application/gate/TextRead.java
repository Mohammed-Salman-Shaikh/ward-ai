package dev.ward.application.gate;

import dev.ward.analysis.domain.ir.TextFile;
import dev.ward.analysis.domain.rule.RuleExecutionError;
import java.util.List;

/**
 * The text files of a project that the {@code secrets} check scans.
 *
 * @param files the files, sorted by path
 * @param errors the files that could not be read; each is an execution error
 * @param skipped the files that are too large to scan; each is reported as not scanned
 */
public record TextRead(
    List<TextFile> files,
    List<RuleExecutionError> errors,
    List<RuleExecutionError> skipped
) {
  /** No files, no errors and no skipped files. */
  public static final TextRead EMPTY = new TextRead(List.of(), List.of(), List.of());

  /** Copies the lists. */
  public TextRead {
    files = List.copyOf(files);
    errors = List.copyOf(errors);
    skipped = List.copyOf(skipped);
  }
}
