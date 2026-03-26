package io.openliberty.guides.openrewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;

/**
 * Recipe to add MicroProfile Telemetry (OpenTelemetry) imports.
 */
public class AddTelemetryImports extends Recipe {

    @Override
    public String getDisplayName() {
        return "Add MicroProfile Telemetry imports";
    }

    @Override
    public String getDescription() {
        return "Adds necessary imports for OpenTelemetry Meter API and CDI injection.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new AddTelemetryImportsVisitor();
    }

    private static class AddTelemetryImportsVisitor extends JavaIsoVisitor<ExecutionContext> {

        @Override
        public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
            cu = super.visitCompilationUnit(cu, ctx);
            
            // Add OpenTelemetry imports using maybeAddImport
            maybeAddImport("io.opentelemetry.api.metrics.Meter");
            maybeAddImport("io.opentelemetry.api.metrics.LongCounter");
            maybeAddImport("io.opentelemetry.api.metrics.DoubleHistogram");
            maybeAddImport("io.opentelemetry.api.metrics.ObservableLongGauge");
            maybeAddImport("jakarta.inject.Inject");
            maybeAddImport("jakarta.annotation.PostConstruct");
            
            return cu;
        }
    }
}

// Made with Bob
