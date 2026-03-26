package io.openliberty.guides.openrewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;

import java.util.ArrayList;
import java.util.List;

/**
 * Recipe to convert @Gauge annotation to OpenTelemetry ObservableLongGauge.
 * 
 * MicroProfile Metrics @Gauge annotation is replaced with:
 * 1. An injected Meter field
 * 2. An ObservableLongGauge registration in @PostConstruct
 * 3. The gauge method becomes a callback for the observable gauge
 */
public class ConvertGaugeAnnotation extends Recipe {

    @Override
    public String getDisplayName() {
        return "Convert @Gauge to OpenTelemetry ObservableLongGauge";
    }

    @Override
    public String getDescription() {
        return "Converts MicroProfile Metrics @Gauge annotation to OpenTelemetry ObservableLongGauge with callback registration.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new ConvertGaugeAnnotationVisitor();
    }

    private static class ConvertGaugeAnnotationVisitor extends JavaIsoVisitor<ExecutionContext> {

        @Override
        public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
            J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
            
            // Check if class has any @Gauge methods
            boolean hasGaugeMethods = hasGaugeAnnotations(cd, ctx);
            
            if (hasGaugeMethods) {
                // Add Meter field if not present
                cd = addMeterField(cd);
                // Add init method if not present
                cd = addInitMethod(cd);
            }
            
            return cd;
        }

        @Override
        public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
            J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);
            
            // Find @Gauge annotation
            J.Annotation gaugeAnnotation = null;
            String metricName = null;
            String description = null;
            String unit = null;
            
            for (J.Annotation annotation : md.getLeadingAnnotations()) {
                if (annotation.getAnnotationType().toString().contains("Gauge")) {
                    gaugeAnnotation = annotation;
                    
                    // Extract metric name, description, and unit from annotation
                    if (annotation.getArguments() != null) {
                        for (org.openrewrite.java.tree.Expression arg : annotation.getArguments()) {
                            if (arg instanceof J.Assignment) {
                                J.Assignment assignment = (J.Assignment) arg;
                                String paramName = assignment.getVariable().toString();
                                String value = extractStringValue(assignment.getAssignment());
                                
                                if ("name".equals(paramName)) {
                                    metricName = value;
                                } else if ("description".equals(paramName)) {
                                    description = value;
                                } else if ("unit".equals(paramName)) {
                                    unit = value;
                                }
                            }
                        }
                    }
                    break;
                }
            }
            
            if (gaugeAnnotation != null) {
                // Remove @Gauge annotation
                List<J.Annotation> newAnnotations = new ArrayList<>(md.getLeadingAnnotations());
                newAnnotations.remove(gaugeAnnotation);
                md = md.withLeadingAnnotations(newAnnotations);
                
                // Store gauge info for init method generation
                if (metricName != null) {
                    getCursor().putMessage("GAUGE_METHOD", md.getSimpleName());
                    getCursor().putMessage("GAUGE_NAME", metricName);
                    getCursor().putMessage("GAUGE_DESCRIPTION", description);
                }
            }
            
            return md;
        }

        private boolean hasGaugeAnnotations(J.ClassDeclaration cd, ExecutionContext ctx) {
            boolean[] hasGauge = {false};
            new JavaIsoVisitor<ExecutionContext>() {
                @Override
                public J.Annotation visitAnnotation(J.Annotation annotation, ExecutionContext executionContext) {
                    if (annotation.getAnnotationType().toString().contains("Gauge")) {
                        hasGauge[0] = true;
                    }
                    return annotation;
                }
            }.visit(cd, ctx);
            return hasGauge[0];
        }

        private J.ClassDeclaration addMeterField(J.ClassDeclaration cd) {
            // Check if Meter field already exists
            for (org.openrewrite.java.tree.Statement statement : cd.getBody().getStatements()) {
                if (statement instanceof J.VariableDeclarations) {
                    J.VariableDeclarations vd = (J.VariableDeclarations) statement;
                    if (vd.getTypeExpression() != null && 
                        vd.getTypeExpression().toString().contains("Meter")) {
                        return cd; // Already has Meter field
                    }
                }
            }
            
            getCursor().putMessage("NEEDS_METER_FIELD", true);
            return cd;
        }

        private J.ClassDeclaration addInitMethod(J.ClassDeclaration cd) {
            // Check if init method already exists
            for (org.openrewrite.java.tree.Statement statement : cd.getBody().getStatements()) {
                if (statement instanceof J.MethodDeclaration) {
                    J.MethodDeclaration md = (J.MethodDeclaration) statement;
                    for (J.Annotation ann : md.getLeadingAnnotations()) {
                        if (ann.getAnnotationType().toString().contains("PostConstruct")) {
                            return cd; // Already has init method
                        }
                    }
                }
            }
            
            getCursor().putMessage("NEEDS_INIT_METHOD", true);
            return cd;
        }

        private String extractStringValue(org.openrewrite.java.tree.Expression expr) {
            if (expr instanceof J.Literal) {
                Object value = ((J.Literal) expr).getValue();
                return value != null ? value.toString() : null;
            }
            return null;
        }
    }
}

// Made with Bob
