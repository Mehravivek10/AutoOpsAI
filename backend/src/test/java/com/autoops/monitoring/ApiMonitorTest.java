package com.autoops.monitoring;

import com.autoops.entity.ResourceEntity;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ApiMonitorTest {

    @Test
    void extractsNumericDatasetValuesAndUnitsFromJson() {
        ResourceEntity resource = new ResourceEntity();
        resource.setId(UUID.randomUUID());
        resource.setResourceUrl("https://api.example.test/weather");
        String body = """
                {
                  "current": {"temperature_2m": 21.5, "relative_humidity_2m": 62},
                  "current_units": {"temperature_2m": "°C", "relative_humidity_2m": "%"}
                }
                """;
        var result = new HttpProbe.ProbeResult(200, 125, true, null, Instant.parse("2026-12-02T00:00:00Z"), body);

        var metrics = ApiMonitor.extractNumericData(resource, result);

        assertThat(metrics).hasSize(2);
        assertThat(metrics).extracting(Metric::getMetricType)
                .containsExactly("DATA_CURRENT_TEMPERATURE_2M", "DATA_CURRENT_RELATIVE_HUMIDITY_2M");
        assertThat(metrics.get(0).getValue()).isEqualTo(21.5);
        assertThat(metrics.get(0).getMetadata()).containsEntry("unit", "°C");
        assertThat(metrics.get(0).getMetadata()).containsEntry("jsonPath", "$.current.temperature_2m");
    }

    @Test
    void ignoresNonJsonResponses() {
        ResourceEntity resource = new ResourceEntity();
        resource.setId(UUID.randomUUID());
        resource.setResourceUrl("https://example.test");
        var result = new HttpProbe.ProbeResult(200, 80, true, null, Instant.now(), "<html>ok</html>");

        assertThat(ApiMonitor.extractNumericData(resource, result)).isEmpty();
    }

    @Test
    void extractsStableSchemaPathsForArrayItems() {
        ResourceEntity resource = new ResourceEntity();
        resource.setId(UUID.randomUUID());
        resource.setResourceUrl("https://example.test/items");
        var result = new HttpProbe.ProbeResult(200, 80, true, null, Instant.now(), """
                {"items":[{"id":1,"name":"one"},{"id":2,"name":"two"}]}
                """);

        Metric snapshot = ApiMonitor.extractSchemaSnapshot(resource, result);

        assertThat(snapshot.getMetricType()).isEqualTo("SCHEMA_SNAPSHOT");
        @SuppressWarnings("unchecked")
        var schema = (java.util.Map<String, String>) snapshot.getMetadata().get("schema");
        assertThat(schema)
                .containsEntry("$", "object")
                .containsEntry("$.items", "array")
                .containsEntry("$.items[*]", "object")
                .containsEntry("$.items[*].id", "number")
                .containsEntry("$.items[*].name", "string")
                .doesNotContainKey("$.items[0].id");
    }

    @Test
    void mergesTypesForHeterogeneousArrayValues() {
        ResourceEntity resource = new ResourceEntity();
        resource.setId(UUID.randomUUID());
        resource.setResourceUrl("https://example.test/items");
        var result = new HttpProbe.ProbeResult(200, 80, true, null, Instant.now(),
                "{\"values\":[1,\"two\",true]}");

        Metric snapshot = ApiMonitor.extractSchemaSnapshot(resource, result);

        @SuppressWarnings("unchecked")
        var schema = (java.util.Map<String, String>) snapshot.getMetadata().get("schema");
        assertThat(schema.get("$.values[*]")).isEqualTo("boolean|number|string");

        var reorderedResult = new HttpProbe.ProbeResult(200, 80, true, null, Instant.now(),
                "{\"values\":[true,\"two\",1]}");
        @SuppressWarnings("unchecked")
        var reorderedSchema = (java.util.Map<String, String>) ApiMonitor
                .extractSchemaSnapshot(resource, reorderedResult).getMetadata().get("schema");
        assertThat(reorderedSchema).isEqualTo(schema);
    }

    @Test
    void ignoresNonJsonSchemaResponses() {
        ResourceEntity resource = new ResourceEntity();
        resource.setId(UUID.randomUUID());
        resource.setResourceUrl("https://example.test");
        var result = new HttpProbe.ProbeResult(200, 80, true, null, Instant.now(), "<html>ok</html>");

        assertThat(ApiMonitor.extractSchemaSnapshot(resource, result)).isNull();
    }
}
