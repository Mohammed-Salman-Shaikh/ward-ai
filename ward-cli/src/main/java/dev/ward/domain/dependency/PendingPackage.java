package dev.ward.domain.dependency;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

/** The mutable state of one package while a source is read. */
final class PendingPackage {
  boolean seen;
  boolean released = true;
  boolean direct;
  int line;
  String declaredIn = "";
  DependencyScope scope;
  final Set<PackageId> requiredBy = new TreeSet<>();
  final Set<RequestedVersion> requested = new HashSet<>();
  final Set<String> configurations = new TreeSet<>();
}
