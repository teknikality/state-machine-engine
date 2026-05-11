package com.example.statemachine.model;

import java.util.List;

public record Pipeline(String id,
                       String name,
                       List<Stage> stages,
                       List<TransitionRule> transitionRules) {

    public Pipeline {
        stages = stages == null ? List.of() : List.copyOf(stages);
        transitionRules = transitionRules == null ? List.of() : List.copyOf(transitionRules);
    }
}
