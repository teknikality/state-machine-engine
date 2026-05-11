package com.example.statemachine.service;

import com.example.statemachine.model.Pipeline;
import com.example.statemachine.model.Stage;
import com.example.statemachine.model.TransitionRule;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class PipelineService {

    private final Map<String, Pipeline> pipelines = new ConcurrentHashMap<>();

    public Pipeline createPipeline(String name, List<Stage> stages, List<TransitionRule> transitionRules) {
        List<Stage> safeStages = stages != null ? stages : new ArrayList<>();
        List<TransitionRule> safeRules = transitionRules != null ? transitionRules : new ArrayList<>();

        Set<String> stageIds = new HashSet<>();
        for (Stage s : safeStages) {
            if (!stageIds.add(s.id())) {
                throw new IllegalArgumentException("Duplicate stage id: '" + s.id() + "'");
            }
        }

        for (TransitionRule r : safeRules) {
            if (!stageIds.contains(r.fromStage())) {
                throw new IllegalArgumentException(
                        "Transition rule references unknown fromStage: '" + r.fromStage() + "'");
            }
            if (!stageIds.contains(r.toStage())) {
                throw new IllegalArgumentException(
                        "Transition rule references unknown toStage: '" + r.toStage() + "'");
            }
        }

        String id = UUID.randomUUID().toString();
        Pipeline pipeline = new Pipeline(id, name, safeStages, safeRules);
        pipelines.put(id, pipeline);
        return pipeline;
    }

    public TransitionValidation validateTransition(String pipelineId,
                                                   String fromStage,
                                                   String toStage,
                                                   String condition) {
        Pipeline pipeline = pipelines.get(pipelineId);
        if (pipeline == null) {
            throw new ResourceNotFoundException("Pipeline not found: " + pipelineId);
        }

        Stage fromStageObj = pipeline.stages().stream()
                .filter(s -> Objects.equals(s.id(), fromStage))
                .findFirst()
                .orElse(null);
        if (fromStageObj != null && fromStageObj.endStage()) {
            return new TransitionValidation(false,
                    "Cannot transition out of terminal stage '" + fromStage + "'");
        }

        List<TransitionRule> matchingRules = pipeline.transitionRules().stream()
                .filter(r -> Objects.equals(r.fromStage(), fromStage)
                        && Objects.equals(r.toStage(), toStage))
                .toList();

        if (matchingRules.isEmpty()) {
            return new TransitionValidation(false,
                    "No transition rule defined from '" + fromStage + "' to '" + toStage + "'");
        }

        for (TransitionRule rule : matchingRules) {
            if (!rule.enforceCondition() || Objects.equals(rule.condition(), condition)) {
                return new TransitionValidation(true, null);
            }
        }

        String required = matchingRules.stream()
                .filter(TransitionRule::enforceCondition)
                .map(r -> "'" + r.condition() + "'")
                .collect(Collectors.joining(", "));
        return new TransitionValidation(false,
                "Condition mismatch for transition '" + fromStage + "' -> '" + toStage
                        + "': rule requires " + required + " but received '" + condition + "'");
    }

    public Pipeline getPipeline(String pipelineId) {
        Pipeline pipeline = pipelines.get(pipelineId);
        if (pipeline == null) {
            throw new ResourceNotFoundException("Pipeline not found: " + pipelineId);
        }
        return pipeline;
    }
}
