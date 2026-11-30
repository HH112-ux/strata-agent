package io.strata.workflow;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class WorkflowJson {

  static final ObjectMapper MAPPER = new ObjectMapper();

  private WorkflowJson() {}

  static Map<String, Object> copyMap(Map<String, Object> value) {
    return MAPPER.convertValue(value, new TypeReference<>() {});
  }

  @SuppressWarnings("unchecked")
  static Map<String, Object> immutableMap(Map<String, Object> value) {
    return (Map<String, Object>) immutableValue(copyMap(value));
  }

  static Object immutableValue(Object value) {
    if (value instanceof Map<?, ?> map) {
      var copy = new LinkedHashMap<String, Object>();
      map.forEach((key, child) -> copy.put(String.valueOf(key), immutableValue(child)));
      return Collections.unmodifiableMap(copy);
    }
    if (value instanceof List<?> list) {
      return list.stream().map(WorkflowJson::immutableValue).toList();
    }
    return value;
  }

  static Object copy(Object value) {
    return MAPPER.convertValue(value, Object.class);
  }

  static Resolved resolve(String path, Object root) {
    if (path == null || path.isBlank()) {
      throw new IllegalArgumentException("condition path must not be blank");
    }
    if ("$".equals(path)) {
      return new Resolved(true, root);
    }
    if (!path.startsWith("$.")) {
      throw new IllegalArgumentException("condition path must start with '$'");
    }
    Object current = root;
    for (String segment : path.substring(2).split("\\.")) {
      if (current instanceof Map<?, ?> map) {
        if (!map.containsKey(segment)) {
          return new Resolved(false, null);
        }
        current = map.get(segment);
      } else if (current instanceof List<?> list) {
        int index;
        try {
          index = Integer.parseInt(segment);
        } catch (NumberFormatException e) {
          return new Resolved(false, null);
        }
        if (index < 0 || index >= list.size()) {
          return new Resolved(false, null);
        }
        current = list.get(index);
      } else {
        return new Resolved(false, null);
      }
    }
    return new Resolved(true, current);
  }

  record Resolved(boolean found, Object value) {}
}
