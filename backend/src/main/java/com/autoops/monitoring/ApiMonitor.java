package com.autoops.monitoring;

import com.autoops.entity.ResourceEntity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.schedulers.Schedulers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

public class ApiMonitor implements Monitor {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final int MAX_DATA_METRICS = 25;
    private static final int MAX_SCHEMA_ARRAY_ITEMS = 100;

    @Override
    public Observable<Metric> monitor(ResourceEntity resource, int intervalSeconds) {
        return Observable.interval(0, Math.max(1, intervalSeconds), TimeUnit.SECONDS)
                .observeOn(Schedulers.io())
                .flatMap(tick -> Observable.fromCallable(() -> HttpProbe.probe(resource.getResourceUrl(), true)))
                .flatMap(result -> {
                    Map<String, Object> meta = new HashMap<>();
                    meta.put("url", resource.getResourceUrl());
                    meta.put("statusCode", result.statusCode());
                    meta.put("timestamp", result.timestamp().toString());
                    if (result.error() != null) meta.put("error", result.error());

                    double availability = result.success() ? 100.0 : 0.0;
                    double errorRate = result.success() ? 0.0 : 100.0;
                    Metric respTime = new Metric(resource.getId(), "RESPONSE_TIME", (double) result.latencyMs(), result.timestamp(), meta);
                    Metric statusCode = new Metric(resource.getId(), "STATUS_CODE", (double) result.statusCode(), result.timestamp(), meta);
                    Metric availabilityMetric = new Metric(resource.getId(), "AVAILABILITY", availability, result.timestamp(), meta);
                    Metric errorRateMetric = new Metric(resource.getId(), "ERROR_RATE", errorRate, result.timestamp(), meta);
                    var metrics = new ArrayList<Metric>();
                    metrics.add(respTime);
                    metrics.add(statusCode);
                    metrics.add(availabilityMetric);
                    metrics.add(errorRateMetric);
                    if (result.success()) {
                        metrics.addAll(extractNumericData(resource, result));
                        Metric schemaSnapshot = extractSchemaSnapshot(resource, result);
                        if (schemaSnapshot != null) metrics.add(schemaSnapshot);
                    }
                    return Observable.fromIterable(metrics);
                })
                .retry(3);
    }

    static java.util.List<Metric> extractNumericData(ResourceEntity resource, HttpProbe.ProbeResult result) {
        if (result.responseBody() == null || result.responseBody().isBlank()) return java.util.List.of();
        try {
            JsonNode root = OBJECT_MAPPER.readTree(result.responseBody());
            var values = new ArrayList<Metric>();
            collectNumericValues(root, "", root, resource, result, values, 0);
            return values;
        } catch (Exception ex) {
            return java.util.List.of();
        }
    }

    static Metric extractSchemaSnapshot(ResourceEntity resource, HttpProbe.ProbeResult result) {
        if (result.responseBody() == null || result.responseBody().isBlank()) return null;
        try {
            JsonNode root = OBJECT_MAPPER.readTree(result.responseBody());
            TreeMap<String, String> schema = new TreeMap<>();
            collectSchema(root, "$", schema, 0);
            return new Metric(resource.getId(), "SCHEMA_SNAPSHOT", null, result.timestamp(),
                    Map.of("schema", schema));
        } catch (Exception ex) {
            return null;
        }
    }

    private static void collectSchema(JsonNode node, String path, Map<String, String> schema, int depth) {
        if (schema.size() >= 250 || depth > 8) return;
        schema.merge(path, jsonType(node), ApiMonitor::mergeSchemaTypes);
        if (node.isObject()) {
            var fields = node.fields();
            TreeMap<String, JsonNode> orderedFields = new TreeMap<>();
            while (fields.hasNext()) {
                var entry = fields.next();
                orderedFields.put(entry.getKey(), entry.getValue());
            }
            for (var entry : orderedFields.entrySet()) {
                if (schema.size() >= 250) break;
                collectSchema(entry.getValue(), path + "." + entry.getKey(), schema, depth + 1);
            }
        } else if (node.isArray() && !node.isEmpty()) {
            int inspected = 0;
            for (JsonNode child : node) {
                collectSchema(child, path + "[*]", schema, depth + 1);
                if (schema.size() >= 250 || ++inspected >= MAX_SCHEMA_ARRAY_ITEMS) break;
            }
        }
    }

    private static String mergeSchemaTypes(String existing, String observed) {
        TreeSet<String> types = new TreeSet<>(java.util.List.of(existing.split("\\|")));
        types.add(observed);
        return String.join("|", types);
    }

    private static String jsonType(JsonNode node) {
        if (node.isObject()) return "object";
        if (node.isArray()) return "array";
        if (node.isNumber()) return "number";
        if (node.isTextual()) return "string";
        if (node.isBoolean()) return "boolean";
        return "null";
    }

    private static void collectNumericValues(
            JsonNode node, String path, JsonNode root, ResourceEntity resource,
            HttpProbe.ProbeResult result, java.util.List<Metric> metrics, int depth) {
        if (metrics.size() >= MAX_DATA_METRICS || depth > 6) return;
        if (node.isNumber()) {
            String metricType = ("DATA_" + path)
                    .toUpperCase(java.util.Locale.ROOT)
                    .replaceAll("[^A-Z0-9]+", "_")
                    .replaceAll("_+$", "");
            if (metricType.length() > 100) metricType = metricType.substring(0, 100);
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("source", resource.getResourceUrl());
            metadata.put("jsonPath", path.isBlank() ? "$" : "$." + path);
            metadata.put("statusCode", result.statusCode());
            metadata.put("timestamp", result.timestamp().toString());
            String unit = getUnit(root, path);
            if (unit != null) metadata.put("unit", unit);
            metrics.add(new Metric(resource.getId(), metricType, node.doubleValue(), result.timestamp(), metadata));
            return;
        }
        if (node.isObject()) {
            var fields = node.fields();
            while (fields.hasNext() && metrics.size() < MAX_DATA_METRICS) {
                var entry = fields.next();
                if (entry.getKey().endsWith("_units")) continue;
                String childPath = path.isBlank() ? entry.getKey() : path + "." + entry.getKey();
                collectNumericValues(entry.getValue(), childPath, root, resource, result, metrics, depth + 1);
            }
        } else if (node.isArray()) {
            for (int index = 0; index < node.size() && metrics.size() < MAX_DATA_METRICS; index++) {
                String childPath = path + "." + index;
                collectNumericValues(node.get(index), childPath, root, resource, result, metrics, depth + 1);
            }
        }
    }

    private static String getUnit(JsonNode root, String path) {
        if (!path.startsWith("current.")) return null;
        String unit = root.path("current_units").path(path.substring("current.".length())).asText();
        return unit.isBlank() ? null : unit;
    }
}