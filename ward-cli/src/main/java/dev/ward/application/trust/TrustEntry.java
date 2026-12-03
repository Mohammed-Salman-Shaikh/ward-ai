package dev.ward.application.trust;

import dev.ward.domain.dependency.Dependency;
import dev.ward.domain.project.Project;

/** A resolved package with the project whose inventory holds it. */
record TrustEntry(Project project, Dependency dependency) {}
