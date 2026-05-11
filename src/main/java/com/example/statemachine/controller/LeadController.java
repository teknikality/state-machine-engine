package com.example.statemachine.controller;

import com.example.statemachine.dto.CreateLeadRequest;
import com.example.statemachine.dto.ErrorResponse;
import com.example.statemachine.dto.InvalidTransitionResponse;
import com.example.statemachine.dto.TransitionLeadRequest;
import com.example.statemachine.model.Lead;
import com.example.statemachine.model.LeadHistoryEntry;
import com.example.statemachine.service.IdempotencyService;
import com.example.statemachine.service.InvalidTransitionException;
import com.example.statemachine.service.LeadService;
import com.example.statemachine.service.ResourceNotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Leads", description = "Create leads, transition them between stages, and inspect history")
public class LeadController {

    private final LeadService leadService;
    private final IdempotencyService idempotencyService;

    public LeadController(LeadService leadService, IdempotencyService idempotencyService) {
        this.leadService = leadService;
        this.idempotencyService = idempotencyService;
    }

    @PostMapping("/lead")
    @Operation(
            summary = "Create a lead",
            description = """
                    Creates a lead inside a pipeline at the specified stage.

                    Validation:
                    - The pipeline must exist.
                    - The stage must be one of the pipeline's defined stage IDs.

                    The lead starts with one history entry recording entry into the initial stage.
                    """
    )
    public Lead createLead(@RequestBody CreateLeadRequest request) {
        return leadService.createLead(request.pipelineId(), request.stage(), request.data());
    }

    @PostMapping("/leads/{id}/transition")
    @Operation(
            summary = "Transition a lead to a new stage",
            description = """
                    Moves a lead to the target stage if a matching transition rule exists.

                    Idempotency (hybrid):
                    1. Supply an `Idempotency-Key` header to make the call replay-safe. Retries with the
                       same key return the cached response (success or failure). Reusing the same key
                       with a different request body returns 409.
                    2. Even without an Idempotency-Key, transitioning to the stage the lead is already at
                       is a no-op success — no new history entry is created.
                    """
    )
    public ResponseEntity<?> transitionLead(
            @PathVariable("id") String id,
            @RequestBody TransitionLeadRequest request,
            @Parameter(
                    in = ParameterIn.HEADER,
                    name = "Idempotency-Key",
                    description = "Optional. Any opaque client-generated string used to deduplicate retries.",
                    required = false
            )
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            Lead lead = leadService.moveLead(id, request.targetState(), request.condition());
            return ResponseEntity.ok(lead);
        }

        String fingerprint = fingerprint(id, request);
        IdempotencyService.CachedResponse result = idempotencyService.executeIdempotent(
                idempotencyKey,
                fingerprint,
                () -> attemptTransition(id, request, fingerprint)
        );
        return ResponseEntity.status(result.status()).body(result.body());
    }

    @GetMapping("/leads/{id}")
    @Operation(summary = "Get a lead by id")
    public Lead getLead(@PathVariable("id") String id) {
        return leadService.getLead(id);
    }

    @GetMapping("/leads/{id}/history")
    @Operation(summary = "Get a lead's full transition history (oldest first)")
    public List<LeadHistoryEntry> getHistory(@PathVariable("id") String id) {
        return leadService.getHistory(id);
    }

    private IdempotencyService.CachedResponse attemptTransition(String id,
                                                                 TransitionLeadRequest request,
                                                                 String fingerprint) {
        try {
            Lead lead = leadService.moveLead(id, request.targetState(), request.condition());
            return new IdempotencyService.CachedResponse(fingerprint, 200, lead);
        } catch (InvalidTransitionException e) {
            return new IdempotencyService.CachedResponse(fingerprint, 400,
                    new InvalidTransitionResponse(
                            "invalid_transition",
                            e.getReason(),
                            e.getFromStage(),
                            e.getToStage(),
                            e.getCondition()
                    ));
        } catch (ResourceNotFoundException e) {
            return new IdempotencyService.CachedResponse(fingerprint, 404,
                    new ErrorResponse("not_found", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return new IdempotencyService.CachedResponse(fingerprint, 400,
                    new ErrorResponse("bad_request", e.getMessage()));
        }
    }

    private String fingerprint(String id, TransitionLeadRequest request) {
        return "transition|" + id + "|" + request.targetState() + "|" + request.condition();
    }
}
