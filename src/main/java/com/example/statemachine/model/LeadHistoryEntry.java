package com.example.statemachine.model;

import java.time.Instant;

public record LeadHistoryEntry(Instant timestamp, String fromStage, String toStage) {
}
