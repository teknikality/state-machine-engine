package com.example.statemachine.model;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record Lead(String id,
                   String pipelineId,
                   String currentStage,
                   Map<String, Object> data,
                   List<LeadHistoryEntry> history) {

    public Lead {
        data = data == null ? Map.of() : Collections.unmodifiableMap(new HashMap<>(data));
        history = history == null ? List.of() : List.copyOf(history);
    }
}
