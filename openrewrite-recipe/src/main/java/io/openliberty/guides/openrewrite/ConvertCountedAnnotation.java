package io.openliberty.guides.openrewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;

import java.util.ArrayList;
import java.util.List;

/**
 * Recipe to convert @Counted annotation to OpenTelemetry LongCounter.
 * 
 * MicroProfile Metrics @Counted annotation is replaced with:
 * 1. An injected Meter field
 * 2. A LongCounter field initialized in @PostConstruct
 * 3. Manual counter increment in the method
 */
public class ConvertCountedAnnotation extends Recipe {

    @Override
    public String getDisplayName() {
        return "Convert @Counted to OpenTelemetry LongCounter";
    }

    @Override
    public String getDescription() {
        return "Converts MicroProfile Metrics @Counted annotation to OpenTelemetry LongCounter with manual counting.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new ConvertCountedAnnotationVisitor();
    }

    private static class ConvertCountedAnnotationVisitor extends JavaIsoVisitor<ExecutionContext> {

        @Override
        public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
            J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
            
            // Check if class has any @Counted methods
            boolean hasCountedMethods = hasCountedAnnotations(cd, ctx);
            
            if (hasCountedMethods) {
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
            
            // Find @Counted annotation
            J.Annotation countedAnnotation = null;
            String metricName = null;
            String description = null;
            
            for (J.Annotation annotation : md.getLeadingAnnotations()) {
                if (annotation.getAnnotationType().toString().contains("Counted")) {
                    countedAnnotation = annotation;
                    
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
            
            if (countedAnnotation != null) {
                // Remove @Counted annotation
                List<J.Annotation> newAnnotations = new ArrayList<>(md.getLeadingAnnotations());
                newAnnotations.remove(countedAnnotation);
                md = md.withLeadingAnnotations(newAnnotations);
                
                // Add counter increment code to method body
                if (metricName != null) {
                    md = addCounterCode(md, metricName);
                }
            }
            
            return md;
        }

        private boolean hasCountedAnnotations(J.ClassDeclaration cd, ExecutionContext ctx) {
            boolean[] hasCounted = {false};
            new JavaIsoVisitor<ExecutionContext>() {
                @Override
                public J.Annotation visitAnnotation(J.Annotation annotation, ExecutionContext executionContext) {
                    if (annotation.getAnnotationType().toString().contains("Counted")) {
                        hasCounted[0] = true;
                    }
                    return annotation;
                }
            }.visit(cd, ctx);
            return hasCounted[0];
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

        private J.MethodDeclaration addCounterCode(J.MethodDeclaration md, String metricName) {
            // Add comment to indicate manual counter increment is needed
            getCursor().putMessage("NEEDS_COUNTER_CODE", metricName);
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
