package com.example.statemachine.service;

public class InvalidTransitionException extends RuntimeException {

    private final String fromStage;
    private final String toStage;
    private final String condition;

    public InvalidTransitionException(String fromStage,
                                      String toStage,
                                      String condition,
                                      String reason) {
        super(reason);
        this.fromStage = fromStage;
        this.toStage = toStage;
        this.condition = condition;
    }

    public String getFromStage() {
        return fromStage;
    }

    public String getToStage() {
        return toStage;
    }

    public String getCondition() {
        return condition;
    }

    public String getReason() {
        return getMessage();
    }
}
