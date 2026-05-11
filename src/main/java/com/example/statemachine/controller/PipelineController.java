package com.example.statemachine.controller;

import com.example.statemachine.dto.CreatePipelineRequest;
import com.example.statemachine.model.Pipeline;
import com.example.statemachine.service.PipelineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/pipeline")
@Tag(name = "Pipelines", description = "Define the stages and transition rules a lead can traverse")
public class PipelineController {

    private final PipelineService pipelineService;

    public PipelineController(PipelineService pipelineService) {
        this.pipelineService = pipelineService;
    }

    @PostMapping
    @Operation(
            summary = "Create a pipeline",
            description = """
                    Creates a pipeline with stages and transition rules.

                    Validation:
                    - Stage IDs must be unique within the pipeline.
                    - Every transition rule's fromStage and toStage must reference a stage in the pipeline.
                    """
    )
    public Pipeline createPipeline(@RequestBody CreatePipelineRequest request) {
        return pipelineService.createPipeline(request.name(), request.stages(), request.transitions());
    }
}
