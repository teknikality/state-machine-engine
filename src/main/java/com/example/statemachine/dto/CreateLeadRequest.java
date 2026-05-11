package com.example.statemachine.dto;

import java.util.Map;

public record CreateLeadRequest(String pipelineId,
                                String stage,
                                Map<String, Object> data) {
}
