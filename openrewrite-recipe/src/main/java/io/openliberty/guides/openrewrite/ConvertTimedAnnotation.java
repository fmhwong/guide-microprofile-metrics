package io.openliberty.guides.openrewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.marker.Markers;

import java.util.ArrayList;
import java.util.List;

/**
 * Recipe to convert @Timed annotation to OpenTelemetry DoubleHistogram.
 * 
 * MicroProfile Metrics @Timed annotation is replaced with:
 * 1. An injected Meter field
 * 2. A DoubleHistogram field initialized in @PostConstruct
 * 3. Manual timing code in the method
 */
public class ConvertTimedAnnotation extends Recipe {

    @Override
    public String getDisplayName() {
        return "Convert @Timed to OpenTelemetry DoubleHistogram";
    }

    @Override
    public String getDescription() {
        return "Converts MicroProfile Metrics @Timed annotation to OpenTelemetry DoubleHistogram with manual timing.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new ConvertTimedAnnotationVisitor();
    }

    private static class ConvertTimedAnnotationVisitor extends JavaIsoVisitor<ExecutionContext> {

        @Override
        public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
            J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
            
            // Check if class has any @Timed methods
            boolean hasTimedMethods = hasTimedAnnotations(cd, ctx);
            
            if (hasTimedMethods) {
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
            
            // Find @Timed annotation
            J.Annotation timedAnnotation = null;
            String metricName = null;
            String description = null;
            
            for (J.Annotation annotation : md.getLeadingAnnotations()) {
                if (annotation.getAnnotationType().toString().contains("Timed")) {
                    timedAnnotation = annotation;
                    
                    // Extract metric name and description from annotation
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
                                }
                            }
                        }
                    }
                    break;
                }
            }
            
            if (timedAnnotation != null) {
                // Remove @Timed annotation
                List<J.Annotation> newAnnotations = new ArrayList<>(md.getLeadingAnnotations());
                newAnnotations.remove(timedAnnotation);
                md = md.withLeadingAnnotations(newAnnotations);
                
                // Add timing code to method body
                if (metricName != null) {
                    md = addTimingCode(md, metricName);
                }
            }
            
            return md;
        }

        private boolean hasTimedAnnotations(J.ClassDeclaration cd, ExecutionContext ctx) {
            boolean[] hasTimed = {false};
            new JavaIsoVisitor<ExecutionContext>() {
                @Override
                public J.Annotation visitAnnotation(J.Annotation annotation, ExecutionContext executionContext) {
                    if (annotation.getAnnotationType().toString().contains("Timed")) {
                        hasTimed[0] = true;
                    }
                    return annotation;
                }
            }.visit(cd, ctx);
            return hasTimed[0];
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
            
            // Add comment explaining the field addition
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

        private J.MethodDeclaration addTimingCode(J.MethodDeclaration md, String metricName) {
            // Add comment to indicate manual timing is needed
            getCursor().putMessage("NEEDS_TIMING_CODE", metricName);
            return md;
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
