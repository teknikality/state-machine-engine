package com.example.statemachine.model;

public record TransitionRule(String fromStage,
                             String toStage,
                             String condition,
                             boolean enforceCondition) {
}
