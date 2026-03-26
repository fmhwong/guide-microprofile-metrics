package io.openliberty.guides.openrewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.tree.J;

import java.util.Comparator;

/**
 * Main recipe to migrate from MicroProfile Metrics to MicroProfile Telemetry.
 * This recipe orchestrates multiple sub-recipes to handle different aspects of the migration.
 */
public class MicroProfileMetricsToTelemetry extends Recipe {

    @Override
    public String getDisplayName() {
        return "Migrate MicroProfile Metrics to MicroProfile Telemetry";
    }

    @Override
    public String getDescription() {
        return "Migrates MicroProfile Metrics annotations and APIs to MicroProfile Telemetry (OpenTelemetry) equivalents. " +
               "This includes converting @Timed, @Counted, and @Gauge annotations to OpenTelemetry Meter API calls.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new MicroProfileMetricsToTelemetryVisitor();
    }

    private static class MicroProfileMetricsToTelemetryVisitor extends JavaIsoVisitor<ExecutionContext> {

        @Override
        public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext executionContext) {
            // First, remove old imports
            cu = (J.CompilationUnit) new RemoveMetricsImports().getVisitor().visit(cu, executionContext);
            
            // Then add new imports if metrics annotations were present
            if (hasMetricsAnnotations(cu, executionContext)) {
                cu = (J.CompilationUnit) new AddTelemetryImports().getVisitor().visit(cu, executionContext);
            }
            
            // Convert annotations to Telemetry API calls
            cu = (J.CompilationUnit) new ConvertTimedAnnotation().getVisitor().visit(cu, executionContext);
            cu = (J.CompilationUnit) new ConvertCountedAnnotation().getVisitor().visit(cu, executionContext);
            cu = (J.CompilationUnit) new ConvertGaugeAnnotation().getVisitor().visit(cu, executionContext);
            
            return cu;
        }

        private boolean hasMetricsAnnotations(J.CompilationUnit cu, ExecutionContext executionContext) {
            boolean[] hasAnnotations = {false};
            new JavaIsoVisitor<ExecutionContext>() {
                @Override
                public J.Annotation visitAnnotation(J.Annotation annotation, ExecutionContext ctx) {
                    String annotationType = annotation.getAnnotationType().toString();
                    if (annotationType.contains("Timed") ||
                        annotationType.contains("Counted") ||
                        annotationType.contains("Gauge")) {
                        hasAnnotations[0] = true;
                    }
                    return annotation;
                }
            }.visit(cu, executionContext);
            return hasAnnotations[0];
        }
    }
}

// Made with Bob
