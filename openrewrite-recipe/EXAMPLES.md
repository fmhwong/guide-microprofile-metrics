# Migration Examples

This document provides concrete examples of how the OpenRewrite recipe transforms MicroProfile Metrics code to MicroProfile Telemetry.

## Example 1: Complete Class Migration

### Before Migration (MicroProfile Metrics)

```java
package io.openliberty.guides.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.metrics.MetricUnits;
import org.eclipse.microprofile.metrics.annotation.Counted;
import org.eclipse.microprofile.metrics.annotation.Gauge;
import org.eclipse.microprofile.metrics.annotation.Timed;

import io.openliberty.guides.inventory.model.InventoryList;
import io.openliberty.guides.inventory.model.SystemData;

@ApplicationScoped
public class InventoryManager {

    private List<SystemData> systems = new ArrayList<>();
    private InventoryUtils invUtils = new InventoryUtils();

    @Timed(name = "inventoryProcessingTime",
           tags = {"method=get"},
           absolute = true,
           description = "Time needed to process the inventory")
    public Properties get(String hostname) {
        return invUtils.getProperties(hostname);
    }

    @Timed(name = "inventoryAddingTime",
           absolute = true,
           description = "Time needed to add system properties to the inventory")
    public void add(String hostname, Properties systemProps) {
        Properties props = new Properties();
        props.setProperty("os.name", systemProps.getProperty("os.name"));
        props.setProperty("user.name", systemProps.getProperty("user.name"));

        SystemData host = new SystemData(hostname, props);
        if (!systems.contains(host)) {
            systems.add(host);
        }
    }

    @Timed(name = "inventoryProcessingTime",
           tags = {"method=list"},
           absolute = true,
           description = "Time needed to process the inventory")
    @Counted(name = "inventoryAccessCount",
             absolute = true,
             description = "Number of times the list of systems method is requested")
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

### After Migration (MicroProfile Telemetry)

```java
package io.openliberty.guides.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.annotation.PostConstruct;

import io.opentelemetry.api.metrics.Meter;
import io.opentelemetry.api.metrics.LongCounter;
import io.opentelemetry.api.metrics.DoubleHistogram;

import io.openliberty.guides.inventory.model.InventoryList;
import io.openliberty.guides.inventory.model.SystemData;

@ApplicationScoped
public class InventoryManager {

    @Inject
    private Meter meter;

    private DoubleHistogram inventoryProcessingTimeHistogram;
    private DoubleHistogram inventoryAddingTimeHistogram;
    private LongCounter inventoryAccessCounter;

    private List<SystemData> systems = new ArrayList<>();
    private InventoryUtils invUtils = new InventoryUtils();

    @PostConstruct
    public void init() {
        // Initialize histogram for get method timing
        inventoryProcessingTimeHistogram = meter
            .histogramBuilder("inventoryProcessingTime")
            .setDescription("Time needed to process the inventory")
            .build();

        // Initialize histogram for add method timing
        inventoryAddingTimeHistogram = meter
            .histogramBuilder("inventoryAddingTime")
            .setDescription("Time needed to add system properties to the inventory")
            .build();

        // Initialize counter for list method
        inventoryAccessCounter = meter
            .counterBuilder("inventoryAccessCount")
            .setDescription("Number of times the list of systems method is requested")
            .build();

        // Initialize gauge for inventory size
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
            inventoryProcessingTimeHistogram.record(duration);
        }
    }

    public void add(String hostname, Properties systemProps) {
        long startTime = System.nanoTime();
        try {
            Properties props = new Properties();
            props.setProperty("os.name", systemProps.getProperty("os.name"));
            props.setProperty("user.name", systemProps.getProperty("user.name"));

            SystemData host = new SystemData(hostname, props);
            if (!systems.contains(host)) {
                systems.add(host);
            }
        } finally {
            double duration = (System.nanoTime() - startTime) / 1_000_000_000.0;
            inventoryAddingTimeHistogram.record(duration);
        }
    }

    public InventoryList list() {
        inventoryAccessCounter.add(1);
        return new InventoryList(systems);
    }

    public int getTotal() {
        return systems.size();
    }
}
```

## Key Changes Summary

### 1. Imports
- **Removed**: All `org.eclipse.microprofile.metrics.*` imports
- **Added**: 
  - `io.opentelemetry.api.metrics.Meter`
  - `io.opentelemetry.api.metrics.LongCounter`
  - `io.opentelemetry.api.metrics.DoubleHistogram`
  - `jakarta.inject.Inject`
  - `jakarta.annotation.PostConstruct`

### 2. Field Additions
- Added `@Inject private Meter meter;` for metric creation
- Added fields for each metric type (histogram, counter, gauge)

### 3. Initialization Method
- Added `@PostConstruct public void init()` method
- All metrics are initialized in this method
- Gauges use callback pattern instead of annotation

### 4. Method Changes

#### @Timed → Manual Timing
```java
// Before
@Timed(name = "metricName", description = "...")
public void method() {
    // business logic
}

// After
public void method() {
    long startTime = System.nanoTime();
    try {
        // business logic
    } finally {
        double duration = (System.nanoTime() - startTime) / 1_000_000_000.0;
        histogram.record(duration);
    }
}
```

#### @Counted → Manual Increment
```java
// Before
@Counted(name = "metricName", description = "...")
public void method() {
    // business logic
}

// After
public void method() {
    counter.add(1);
    // business logic
}
```

#### @Gauge → Callback Registration
```java
// Before
@Gauge(name = "metricName", description = "...")
public int getValue() {
    return value;
}

// After (in @PostConstruct)
meter.gaugeBuilder("metricName")
    .setDescription("...")
    .buildWithCallback(measurement -> measurement.record(getValue()));

public int getValue() {
    return value;
}
```

## Configuration Changes

### server.xml

```xml
<!-- Before -->
<feature>mpMetrics-5.0</feature>

<!-- After -->
<feature>mpTelemetry-2.0</feature>
```

### pom.xml

The recipe will update dependencies automatically, but you may need to add:

```xml
<dependency>
    <groupId>io.opentelemetry</groupId>
    <artifactId>opentelemetry-api</artifactId>
    <version>1.32.0</version>
    <scope>provided</scope>
</dependency>
```

## Running the Recipe

1. Add the OpenRewrite plugin to your project
2. Run: `mvn rewrite:run`
3. Review the changes
4. Complete any manual steps indicated by TODO comments
5. Test your application

## Notes

- The recipe provides a foundation for migration
- Some manual adjustments may be needed for complex scenarios
- Tags from MicroProfile Metrics need to be converted to OpenTelemetry attributes manually
- Metric naming conventions may differ between the two APIs