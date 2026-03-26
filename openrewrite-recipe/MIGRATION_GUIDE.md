# Migration Guide: MicroProfile Metrics to MicroProfile Telemetry

This guide provides detailed instructions for migrating from MicroProfile Metrics to MicroProfile Telemetry using the OpenRewrite recipe.

## Table of Contents

1. [Overview](#overview)
2. [Before You Begin](#before-you-begin)
3. [Step-by-Step Migration](#step-by-step-migration)
4. [Code Examples](#code-examples)
5. [Testing Your Migration](#testing-your-migration)
6. [Troubleshooting](#troubleshooting)

## Overview

MicroProfile Telemetry 2.0 introduces OpenTelemetry as the standard for observability, replacing the MicroProfile Metrics API. This migration involves:

- Replacing declarative annotations with programmatic API calls
- Injecting `Meter` instances for metric creation
- Manually recording metric values
- Updating server configuration and dependencies

## Before You Begin

### Prerequisites

- [ ] Java 17 or later installed
- [ ] Maven 3.8 or later installed
- [ ] Backup your project or commit current changes to version control
- [ ] Review your current metrics usage
- [ ] Understand the differences between Metrics and Telemetry APIs

### Key Differences

| Aspect | MicroProfile Metrics | MicroProfile Telemetry |
|--------|---------------------|------------------------|
| **Approach** | Declarative (annotations) | Programmatic (API calls) |
| **Metric Creation** | Automatic via annotations | Manual via Meter API |
| **Timing** | Automatic | Manual start/stop |
| **Counting** | Automatic | Manual increment |
| **Gauges** | Method return value | Callback function |
| **Endpoint** | `/metrics` | OpenTelemetry collector |
| **Format** | Prometheus text | OpenTelemetry Protocol (OTLP) |

## Step-by-Step Migration

### Step 1: Install the OpenRewrite Recipe

1. Add the OpenRewrite Maven plugin to your project's `pom.xml`:

```xml
<build>
    <plugins>
        <plugin>
            <groupId>org.openrewrite.maven</groupId>
            <artifactId>rewrite-maven-plugin</artifactId>
            <version>5.42.0</version>
            <configuration>
                <activeRecipes>
                    <recipe>io.openliberty.guides.openrewrite.MicroProfileMetricsToTelemetryRecipe</recipe>
                </activeRecipes>
            </configuration>
            <dependencies>
                <dependency>
                    <groupId>io.openliberty.guides</groupId>
                    <artifactId>microprofile-metrics-to-telemetry-recipe</artifactId>
                    <version>1.0.0</version>
                </dependency>
            </dependencies>
        </plugin>
    </plugins>
</build>
```

### Step 2: Run a Dry Run

Before making any changes, see what the recipe would do:

```bash
mvn rewrite:dryRun
```

Review the output to understand the changes that will be made.

### Step 3: Apply the Recipe

Apply the automated migration:

```bash
mvn rewrite:run
```

### Step 4: Review Generated Code

The recipe will add TODO comments where manual intervention is needed. Search for these comments:

```bash
grep -r "TODO:" src/
```

### Step 5: Complete Manual Migration Steps

For each class with metrics:

#### A. Add Meter Injection

```java
@Inject
private Meter meter;
```

#### B. Add Initialization Method

```java
@PostConstruct
public void init() {
    // Initialize metrics here
}
```

#### C. Initialize Metrics in @PostConstruct

**For Timers (DoubleHistogram):**
```java
private DoubleHistogram processingTimeHistogram;

@PostConstruct
public void init() {
    processingTimeHistogram = meter
        .histogramBuilder("inventoryProcessingTime")
        .setDescription("Time needed to process the inventory")
        .build();
}
```

**For Counters (LongCounter):**
```java
private LongCounter accessCounter;

@PostConstruct
public void init() {
    accessCounter = meter
        .counterBuilder("inventoryAccessCount")
        .setDescription("Number of times the list method is requested")
        .build();
}
```

**For Gauges (ObservableLongGauge):**
```java
@PostConstruct
public void init() {
    meter.gaugeBuilder("inventorySizeGauge")
        .setDescription("Number of systems in the inventory")
        .buildWithCallback(measurement -> measurement.record(getTotal()));
}
```

#### D. Add Manual Metric Recording

**For Timers:**
```java
public Properties get(String hostname) {
    long startTime = System.nanoTime();
    try {
        // Your business logic here
        return invUtils.getProperties(hostname);
    } finally {
        double duration = (System.nanoTime() - startTime) / 1_000_000_000.0;
        processingTimeHistogram.record(duration);
    }
}
```

**For Counters:**
```java
public InventoryList list() {
    accessCounter.add(1);
    // Your business logic here
    return new InventoryList(systems);
}
```

### Step 6: Update Server Configuration

Update your `server.xml`:

```xml
<!-- Remove -->
<feature>mpMetrics-5.0</feature>

<!-- Add -->
<feature>mpTelemetry-2.0</feature>
```

### Step 7: Update Dependencies

Update your `pom.xml` to include OpenTelemetry dependencies:

```xml
<dependency>
    <groupId>io.opentelemetry</groupId>
    <artifactId>opentelemetry-api</artifactId>
    <version>1.32.0</version>
    <scope>provided</scope>
</dependency>
```

### Step 8: Build and Test

```bash
mvn clean install
```

## Code Examples

### Complete Example: InventoryManager Migration

**Before (MicroProfile Metrics):**

```java
package io.openliberty.guides.inventory;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.metrics.MetricUnits;
import org.eclipse.microprofile.metrics.annotation.Counted;
import org.eclipse.microprofile.metrics.annotation.Gauge;
import org.eclipse.microprofile.metrics.annotation.Timed;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

@ApplicationScoped
public class InventoryManager {
    
    private List<SystemData> systems = new ArrayList<>();
    
    @Timed(name = "inventoryProcessingTime",
           tags = {"method=get"},
           absolute = true,
           description = "Time needed to process the inventory")
    public Properties get(String hostname) {
        return invUtils.getProperties(hostname);
    }
    
    @Counted(name = "inventoryAccessCount",
             absolute = true,
             description = "Number of times the list method is requested")
    public InventoryList list() {
        return new InventoryList(systems);
    }
    
    @Gauge(unit = MetricUnits.NONE,
           name = "inventorySizeGauge",
           absolute = true,
           description = "Number of systems in the inventory")
    public int getTotal() {
        return systems.size();
    }
}
```

**After (MicroProfile Telemetry):**

```java
package io.openliberty.guides.inventory;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.annotation.PostConstruct;
import io.opentelemetry.api.metrics.Meter;
import io.opentelemetry.api.metrics.LongCounter;
import io.opentelemetry.api.metrics.DoubleHistogram;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

@ApplicationScoped
public class InventoryManager {
    
    @Inject
    private Meter meter;
    
    private DoubleHistogram processingTimeHistogram;
    private LongCounter accessCounter;
    
    private List<SystemData> systems = new ArrayList<>();
    
    @PostConstruct
    public void init() {
        // Initialize histogram for timing
        processingTimeHistogram = meter
            .histogramBuilder("inventoryProcessingTime")
            .setDescription("Time needed to process the inventory")
            .build();
        
        // Initialize counter
        accessCounter = meter
            .counterBuilder("inventoryAccessCount")
            .setDescription("Number of times the list method is requested")
            .build();
        
        // Initialize gauge with callback
        meter.gaugeBuilder("inventorySizeGauge")
            .setDescription("Number of systems in the inventory")
            .buildWithCallback(measurement -> measurement.record(getTotal()));
    }
    
    public Properties get(String hostname) {
        long startTime = System.nanoTime();
        try {
            return invUtils.getProperties(hostname);
        } finally {
            double duration = (System.nanoTime() - startTime) / 1_000_000_000.0;
            processingTimeHistogram.record(duration);
        }
    }
    
    public InventoryList list() {
        accessCounter.add(1);
        return new InventoryList(systems);
    }
    
    public int getTotal() {
        return systems.size();
    }
}
```

## Testing Your Migration

### 1. Unit Tests

Update your unit tests to verify metric recording:

```java
@Test
void testMetricsAreRecorded() {
    // Arrange
    InventoryManager manager = new InventoryManager();
    manager.init(); // Initialize metrics
    
    // Act
    manager.list();
    
    // Assert
    // Verify counter was incremented
    // Note: You may need to use OpenTelemetry test utilities
}
```

### 2. Integration Tests

Update integration tests to check OpenTelemetry endpoints instead of `/metrics`:

```java
@Test
void testTelemetryEndpoint() {
    // OpenTelemetry metrics are exported via OTLP
    // Configure your test to verify metrics are being exported
}
```

### 3. Manual Verification

1. Start your application
2. Exercise the endpoints that use metrics
3. Check the OpenTelemetry collector or exporter for metrics
4. Verify metric names, descriptions, and values are correct

## Troubleshooting

### Common Issues

#### Issue 1: Meter is null

**Problem:** `NullPointerException` when trying to use `meter`

**Solution:** Ensure:
- `@Inject` annotation is present on the `meter` field
- The class is a CDI bean (has `@ApplicationScoped`, `@RequestScoped`, etc.)
- CDI is enabled in your application

#### Issue 2: Metrics not appearing

**Problem:** Metrics are not being exported

**Solution:**
- Verify `mpTelemetry-2.0` feature is enabled in `server.xml`
- Check OpenTelemetry configuration
- Ensure metrics are being recorded (add logging)
- Verify the OpenTelemetry collector is configured correctly

#### Issue 3: Compilation errors

**Problem:** Code doesn't compile after migration

**Solution:**
- Ensure all OpenTelemetry dependencies are in `pom.xml`
- Check import statements are correct
- Verify Java version is 17 or later

#### Issue 4: Different metric values

**Problem:** Metric values differ from MicroProfile Metrics

**Solution:**
- OpenTelemetry may use different aggregation methods
- Check unit conversions (e.g., nanoseconds to seconds)
- Verify timing logic is correct (start/stop points)

### Getting Help

If you encounter issues:

1. Check the [OpenRewrite documentation](https://docs.openrewrite.org/)
2. Review [MicroProfile Telemetry specification](https://github.com/eclipse/microprofile-telemetry)
3. Consult [OpenTelemetry Java documentation](https://opentelemetry.io/docs/instrumentation/java/)
4. Ask questions on the [Open Liberty community forums](https://openliberty.io/community/)

## Next Steps

After successful migration:

1. **Update Dashboards**: Modify monitoring dashboards to use new metric names/formats
2. **Update Alerts**: Adjust alerting rules for OpenTelemetry metrics
3. **Configure Exporters**: Set up OpenTelemetry exporters (Prometheus, Jaeger, etc.)
4. **Add Tracing**: Consider adding distributed tracing with OpenTelemetry
5. **Document Changes**: Update your project documentation with new metric information

## Rollback Plan

If you need to rollback:

1. Revert code changes: `git revert <commit-hash>`
2. Restore `server.xml` to use `mpMetrics` feature
3. Restore original dependencies in `pom.xml`
4. Rebuild and redeploy

## Conclusion

This migration moves your application from declarative metrics to programmatic observability with OpenTelemetry. While it requires more code, it provides greater flexibility and aligns with industry standards for observability.