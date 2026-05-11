package com.example.statemachine.dto;

public record TransitionLeadRequest(String targetState, String condition) {
}
