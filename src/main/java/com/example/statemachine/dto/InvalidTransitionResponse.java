package com.example.statemachine.dto;

public record InvalidTransitionResponse(String error,
                                        String reason,
                                        String fromStage,
                                        String toStage,
                                        String condition) {
}
