package io.openliberty.guides.openrewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;

/**
 * Recipe to remove MicroProfile Metrics imports.
 */
public class RemoveMetricsImports extends Recipe {

    @Override
    public String getDisplayName() {
        return "Remove MicroProfile Metrics imports";
    }

    @Override
    public String getDescription() {
        return "Removes imports from org.eclipse.microprofile.metrics package.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new RemoveMetricsImportsVisitor();
    }

    private static class RemoveMetricsImportsVisitor extends JavaIsoVisitor<ExecutionContext> {

        @Override
        public J.Import visitImport(J.Import import_, ExecutionContext ctx) {
            J.Import i = super.visitImport(import_, ctx);
            
            if (i.getPackageName().startsWith("org.eclipse.microprofile.metrics")) {
                // Remove the import by returning null
                return null;
            }
            
            return i;
        }
    }
}

// Made with Bob
