package com.example.statemachine.service;

import com.example.statemachine.model.Lead;
import com.example.statemachine.model.LeadHistoryEntry;
import com.example.statemachine.model.Pipeline;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LeadService {

    private final Map<String, Lead> leads = new ConcurrentHashMap<>();
    private final PipelineService pipelineService;

    public LeadService(PipelineService pipelineService) {
        this.pipelineService = pipelineService;
    }

    public Lead createLead(String pipelineId, String stage, Map<String, Object> data) {
        Pipeline pipeline = pipelineService.getPipeline(pipelineId);

        boolean stageExists = pipeline.stages().stream()
                .anyMatch(s -> Objects.equals(s.id(), stage));
        if (!stageExists) {
            throw new IllegalArgumentException(
                    "Stage '" + stage + "' not found in pipeline '" + pipelineId + "'");
        }

        String id = UUID.randomUUID().toString();
        List<LeadHistoryEntry> history = List.of(new LeadHistoryEntry(Instant.now(), null, stage));

        Lead lead = new Lead(id, pipelineId, stage, data, history);
        leads.put(id, lead);
        return lead;
    }

    public Lead moveLead(String leadId, String targetStage, String condition) {
        return leads.compute(leadId, (key, existing) -> {
            if (existing == null) {
                throw new ResourceNotFoundException("Lead not found: " + leadId);
            }

            String fromStage = existing.currentStage();

            if (Objects.equals(fromStage, targetStage)) {
                return existing;
            }

            TransitionValidation result = pipelineService.validateTransition(
                    existing.pipelineId(),
                    fromStage,
                    targetStage,
                    condition
            );
            if (!result.valid()) {
                throw new InvalidTransitionException(fromStage, targetStage, condition, result.reason());
            }

            List<LeadHistoryEntry> newHistory = new ArrayList<>(existing.history());
            newHistory.add(new LeadHistoryEntry(Instant.now(), fromStage, targetStage));

            return new Lead(
                    existing.id(),
                    existing.pipelineId(),
                    targetStage,
                    existing.data(),
                    newHistory
            );
        });
    }

    public Lead getLead(String leadId) {
        Lead lead = leads.get(leadId);
        if (lead == null) {
            throw new ResourceNotFoundException("Lead not found: " + leadId);
        }
        return lead;
    }

    public List<LeadHistoryEntry> getHistory(String leadId) {
        return getLead(leadId).history();
    }
}
