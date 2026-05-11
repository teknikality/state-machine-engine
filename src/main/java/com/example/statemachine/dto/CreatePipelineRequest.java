package com.example.statemachine.dto;

import com.example.statemachine.model.Stage;
import com.example.statemachine.model.TransitionRule;

import java.util.List;

public record CreatePipelineRequest(String name,
                                    List<Stage> stages,
                                    List<TransitionRule> transitions) {
}
