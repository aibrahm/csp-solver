package com.cspsolver.api.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Request for solving a graph coloring problem.
 *
 * <p>The graph is given as a list of node names and a list of undirected edges,
 * each edge a pair of node indices into {@code nodes}. The solver looks for an
 * assignment of one of {@code numColors} colors to every node such that no edge
 * connects two nodes of the same color.
 */
@Schema(description = "Request to solve a graph coloring problem")
public record GraphColoringRequest(
        @Schema(description = "Node names", example = "[\"A\", \"B\", \"C\"]", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty(message = "At least one node is required")
        List<String> nodes,

        @Schema(description = "Undirected edges as pairs of node indices", example = "[[0, 1], [1, 2], [2, 0]]")
        List<List<Integer>> edges,

        @Schema(description = "Number of available colors", example = "3", minimum = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        @Min(value = 1, message = "numColors must be at least 1")
        int numColors,

        @Schema(description = "Timeout in milliseconds", example = "60000", defaultValue = "60000")
        Long timeoutMs,

        @Schema(description = "Variable ordering heuristic", example = "MRV_DEGREE", defaultValue = "MRV_DEGREE",
                allowableValues = {"MRV", "DEGREE", "DOM_WDEG", "MRV_DEGREE"})
        String variableHeuristic,

        @Schema(description = "Whether to use AC-3 preprocessing", example = "true", defaultValue = "true")
        Boolean useAC3
) {
    public GraphColoringRequest {
        if (edges == null) edges = List.of();
        if (timeoutMs == null) timeoutMs = 60000L;
        if (variableHeuristic == null) variableHeuristic = "MRV_DEGREE";
        if (useAC3 == null) useAC3 = true;
    }
}
