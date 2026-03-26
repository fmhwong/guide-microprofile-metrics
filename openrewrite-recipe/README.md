# MicroProfile Metrics to Telemetry Migration Recipe

This OpenRewrite recipe automates the migration from MicroProfile Metrics API to MicroProfile Telemetry (OpenTelemetry) API.

## Overview

MicroProfile Telemetry 2.0 replaces MicroProfile Metrics with OpenTelemetry-based observability. This recipe helps automate the migration by:

1. Removing MicroProfile Metrics imports
2. Adding OpenTelemetry imports
3. Converting `@Timed`, `@Counted`, and `@Gauge` annotations to OpenTelemetry Meter API calls
4. Updating `server.xml` to use `mpTelemetry` feature instead of `mpMetrics`
5. Updating Maven dependencies

## Migration Mapping

### Annotations to API Calls

| MicroProfile Metrics | MicroProfile Telemetry (OpenTelemetry) |
|---------------------|----------------------------------------|
| `@Timed` | `DoubleHistogram` with manual timing |
| `@Counted` | `LongCounter` with manual increment |
| `@Gauge` | `ObservableLongGauge` with callback |

### Example Transformations

#### @Timed Annotation

**Before:**
```java
@Timed(name = "inventoryProcessingTime",
       tags = {"method=get"},
       absolute = true,
       description = "Time needed to process the inventory")
public Properties get(String hostname) {
    return invUtils.getProperties(hostname);
}
```

**After:**
```java
@Inject
private Meter meter;

private DoubleHistogram inventoryProcessingTimeHistogram;

@PostConstruct
public void init() {
    inventoryProcessingTimeHistogram = meter
        .histogramBuilder("inventoryProcessingTime")
        .setDescription("Time needed to process the inventory")
        .build();
}

public Properties get(String hostname) {
    long startTime = System.nanoTime();
    try {
        return invUtils.getProperties(hostname);
    } finally {
        double duration = (System.nanoTime() - startTime) / 1_000_000_000.0;
        inventoryProcessingTimeHistogram.record(duration);
    }
}
```

#### @Counted Annotation

**Before:**
```java
@Counted(name = "inventoryAccessCount",
         absolute = true,
         description = "Number of times the list of systems method is requested")
public InventoryList list() {
    return new InventoryList(systems);
}
```

**After:**
```java
@Inject
private Meter meter;

private LongCounter inventoryAccessCounter;

@PostConstruct
public void init() {
    inventoryAccessCounter = meter
        .counterBuilder("inventoryAccessCount")
        .setDescription("Number of times the list of systems method is requested")
        .build();
}

public InventoryList list() {
    inventoryAccessCounter.add(1);
    return new InventoryList(systems);
}
```

#### @Gauge Annotation

**Before:**
```java
@Gauge(unit = MetricUnits.NONE,
       name = "inventorySizeGauge",
       absolute = true,
       description = "Number of systems in the inventory")
public int getTotal() {
    return systems.size();
}
```

**After:**
```java
@Inject
private Meter meter;

@PostConstruct
public void init() {
    meter.gaugeBuilder("inventorySizeGauge")
        .setDescription("Number of systems in the inventory")
        .buildWithCallback(measurement -> measurement.record(getTotal()));
}

public int getTotal() {
    return systems.size();
}
```

## Usage

### Prerequisites

- Java 17 or later
- Maven 3.8 or later
- OpenRewrite Maven Plugin

### Add OpenRewrite Plugin to Your Project

Add the following to your `pom.xml`:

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

### Run the Recipe

1. **Dry run** (see what changes would be made):
   ```bash
   mvn rewrite:dryRun
   ```

2. **Apply changes**:
   ```bash
   mvn rewrite:run
   ```

3. **Review changes** and commit:
   ```bash
   git diff
   git add .
   git commit -m "Migrate from MicroProfile Metrics to Telemetry"
   ```

## Building the Recipe

To build this recipe project:

```bash
cd openrewrite-recipe
mvn clean install
```

## Testing

Run the tests to verify the recipe works correctly:

```bash
mvn test
```

## What the Recipe Does

### 1. Java Code Changes

- Removes all `org.eclipse.microprofile.metrics.*` imports
- Adds OpenTelemetry imports:
  - `io.opentelemetry.api.metrics.Meter`
  - `io.opentelemetry.api.metrics.LongCounter`
  - `io.opentelemetry.api.metrics.DoubleHistogram`
  - `io.opentelemetry.api.metrics.ObservableLongGauge`
  - `jakarta.inject.Inject`
  - `jakarta.annotation.PostConstruct`
- Converts annotations to manual metric recording
- Adds `@Inject Meter` field to classes using metrics
- Adds `@PostConstruct` initialization method

### 2. Server Configuration (server.xml)

Changes:
```xml
<!-- Before -->
<feature>mpMetrics-5.0</feature>

<!-- After -->
<feature>mpTelemetry-2.0</feature>
```

### 3. Maven Dependencies (pom.xml)

Updates dependencies to use OpenTelemetry instead of MicroProfile Metrics.

## Manual Steps Required

After running the recipe, you may need to:

1. **Review generated TODO comments** - The recipe adds TODO comments where manual code adjustments are needed
2. **Update metric tags** - Convert MicroProfile Metrics tags to OpenTelemetry attributes
3. **Test your application** - Ensure metrics are being collected correctly
4. **Update metric queries** - If you have dashboards or alerts, update them for the new metric names/format

## Important Notes

- **Breaking Changes**: MicroProfile Telemetry uses different metric naming conventions and formats
- **Metric Endpoints**: The metrics endpoint changes from `/metrics` to OpenTelemetry-compatible endpoints
- **Metric Format**: Output format changes from Prometheus text format to OpenTelemetry format
- **Tags vs Attributes**: MicroProfile Metrics "tags" become OpenTelemetry "attributes"

## Additional Resources

- [MicroProfile Telemetry Specification](https://github.com/eclipse/microprofile-telemetry)
- [OpenTelemetry Java Documentation](https://opentelemetry.io/docs/instrumentation/java/)
- [Open Liberty MicroProfile Telemetry Guide](https://openliberty.io/docs/latest/microprofile-telemetry.html)
- [OpenRewrite Documentation](https://docs.openrewrite.org/)

## Contributing

Contributions are welcome! Please submit issues and pull requests to improve this recipe.

## License

This project is licensed under the Eclipse Public License 2.0 - see the LICENSE file for details.