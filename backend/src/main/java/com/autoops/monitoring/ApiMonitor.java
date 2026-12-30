package com.autoops.monitoring;

import com.autoops.entity.ResourceEntity;
import com.autoops.dto.FeedCheckResult;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import io.reactivex.rxjava3.core.Observable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

public class ApiMonitor implements Monitor {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final ObjectReader JSON_READER =
            OBJECT_MAPPER.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private static final int MAX_DATA_METRICS = 25;
    private static final int MAX_SCHEMA_ARRAY_ITEMS = 100;

    private final HttpProbe probe;

    public ApiMonitor(HttpProbe probe) {
        this.probe = probe;
    }

    @Override
    public Observable<Metric> monitor(ResourceEntity resource, int intervalSeconds) {
        return probe.poll(resource.getResourceUrl(), true, intervalSeconds)
                .flatMap(result -> Observable.fromIterable(metricsForPoll(resource, result)))
                .retry(3);
    }

    static List<Metric> metricsForPoll(ResourceEntity resource, HttpProbe.ProbeResult result) {
        var root = result.success() ? readBody(result) : null;
        var checks = resource.getFeedChecks();
        FeedCheckResult evaluated = checks == null ? null : FeedCheckEvaluator.evaluate(checks, result, root);

        Map<String, Object> meta = new HashMap<>();
        meta.put("url", resource.getResourceUrl());
        meta.put("statusCode", result.statusCode());
        meta.put("timestamp", result.timestamp().toString());
        if (result.error() != null) meta.put("error", result.error());
        addCheckEvidence(meta, evaluated);

        var id = resource.getId();
        var timestamp = result.timestamp();
        var metrics = new ArrayList<Metric>();
        metrics.add(new Metric(id, "RESPONSE_TIME", (double) result.latencyMs(), timestamp, meta));
        metrics.add(new Metric(id, "STATUS_CODE", (double) result.statusCode(), timestamp, meta));
        metrics.add(new Metric(id, "AVAILABILITY", result.success() ? 100.0 : 0.0, timestamp, meta));
        metrics.add(new Metric(id, "ERROR_RATE", result.success() ? 0.0 : 100.0, timestamp, meta));
        if (evaluated != null) {
            metrics.add(new Metric(id, "FEED_CHECK_RESULT", null, timestamp,
                    Map.of("revision", resource.getFeedChecksRevision(), "result", evaluated)));
        }
        if (root != null) {
            var dataMetrics = new ArrayList<Metric>();
            collectNumericValues(root, "", root, resource, result, evaluated, dataMetrics, 0);
            metrics.addAll(dataMetrics);
            metrics.add(schemaSnapshot(resource, result, root));
        }
        return metrics;
    }

    private static JsonNode readBody(HttpProbe.ProbeResult result) {
        if (result.responseBody() == null || result.responseBody().isBlank()) return null;
        try {
            return JSON_READER.readTree(result.responseBody());
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            return null;
        }
    }

    private static void addCheckEvidence(Map<String, Object> metadata, FeedCheckResult result) {
        if (result == null) return;
        metadata.put("feedCheckPassed", result.passed());
        if (!result.passed()) {
            var first = result.issues().getFirst();
            metadata.put("feedCheckIssue", first.path() == null ? first.message() : first.path() + " · " + first.message());
        }
    }

    static List<Metric> extractNumericData(ResourceEntity resource, HttpProbe.ProbeResult result) {
        JsonNode root = readBody(result);
        if (root == null) return List.of();
        var values = new ArrayList<Metric>();
        collectNumericValues(root, "", root, resource, result, null, values, 0);
        return values;
    }

    static Metric extractSchemaSnapshot(ResourceEntity resource, HttpProbe.ProbeResult result) {
        JsonNode root = readBody(result);
        return root == null ? null : schemaSnapshot(resource, result, root);
    }

    private static Metric schemaSnapshot(ResourceEntity resource, HttpProbe.ProbeResult result, JsonNode root) {
        TreeMap<String, String> schema = new TreeMap<>();
        collectSchema(root, "$", schema, 0);
        return new Metric(resource.getId(), "SCHEMA_SNAPSHOT", null, result.timestamp(), Map.of("schema", schema));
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
            HttpProbe.ProbeResult result, FeedCheckResult evaluated, List<Metric> metrics, int depth) {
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
            addCheckEvidence(metadata, evaluated);
            double value = node.doubleValue();
            if (Double.isFinite(value)) metrics.add(new Metric(resource.getId(), metricType, value, result.timestamp(), metadata));
            return;
        }
        if (node.isObject()) {
            var fields = node.fields();
            while (fields.hasNext() && metrics.size() < MAX_DATA_METRICS) {
                var entry = fields.next();
                if (entry.getKey().endsWith("_units")) continue;
                String childPath = path.isBlank() ? entry.getKey() : path + "." + entry.getKey();
                collectNumericValues(entry.getValue(), childPath, root, resource, result, evaluated, metrics, depth + 1);
            }
        } else if (node.isArray()) {
            for (int index = 0; index < node.size() && metrics.size() < MAX_DATA_METRICS; index++) {
                String childPath = path + "." + index;
                collectNumericValues(node.get(index), childPath, root, resource, result, evaluated, metrics, depth + 1);
            }
        }
    }

    private static String getUnit(JsonNode root, String path) {
        if (!path.startsWith("current.")) return null;
        String unit = root.path("current_units").path(path.substring("current.".length())).asText();
        return unit.isBlank() ? null : unit;
    }
}