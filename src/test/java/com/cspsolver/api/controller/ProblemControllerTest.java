package com.cspsolver.api.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for ProblemController.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ProblemControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testListProblems() throws Exception {
        mockMvc.perform(get("/api/v1/problems"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].name", is("nqueens")))
                .andExpect(jsonPath("$[1].name", is("sudoku")))
                .andExpect(jsonPath("$[2].name", is("graph-coloring")))
                .andExpect(jsonPath("$[3].name", is("cryptarithmetic")));
    }

    @Test
    void testSolveGraphColoring_Triangle3Colorable() throws Exception {
        // A triangle (K3) needs 3 colors and is colorable with 3.
        String request = """
                {
                    "nodes": ["A", "B", "C"],
                    "edges": [[0, 1], [1, 2], [2, 0]],
                    "numColors": 3
                }
                """;

        mockMvc.perform(post("/api/v1/problems/graph-coloring")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SATISFIABLE")))
                .andExpect(jsonPath("$.satisfiable", is(true)))
                .andExpect(jsonPath("$.solutions[0]", aMapWithSize(3)));
    }

    @Test
    void testSolveGraphColoring_TriangleNot2Colorable() throws Exception {
        // A triangle cannot be colored with 2 colors.
        String request = """
                {
                    "nodes": ["A", "B", "C"],
                    "edges": [[0, 1], [1, 2], [2, 0]],
                    "numColors": 2
                }
                """;

        mockMvc.perform(post("/api/v1/problems/graph-coloring")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UNSATISFIABLE")))
                .andExpect(jsonPath("$.satisfiable", is(false)));
    }

    @Test
    void testSolveGraphColoring_InvalidEdgeIndex() throws Exception {
        String request = """
                {
                    "nodes": ["A", "B"],
                    "edges": [[0, 5]],
                    "numColors": 2
                }
                """;

        mockMvc.perform(post("/api/v1/problems/graph-coloring")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testSolveGraphColoring_EmptyNodes() throws Exception {
        String request = """
                {
                    "nodes": [],
                    "numColors": 3
                }
                """;

        mockMvc.perform(post("/api/v1/problems/graph-coloring")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testSolveNQueens_4Queens() throws Exception {
        String request = """
                {
                    "n": 4
                }
                """;

        mockMvc.perform(post("/api/v1/problems/nqueens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SATISFIABLE")))
                .andExpect(jsonPath("$.satisfiable", is(true)))
                .andExpect(jsonPath("$.solutionCount", is(1)))
                .andExpect(jsonPath("$.solutions", hasSize(1)))
                .andExpect(jsonPath("$.metrics.elapsedTimeMs", greaterThanOrEqualTo(0)));
    }

    @Test
    void testSolveNQueens_8Queens() throws Exception {
        String request = """
                {
                    "n": 8
                }
                """;

        mockMvc.perform(post("/api/v1/problems/nqueens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SATISFIABLE")))
                .andExpect(jsonPath("$.satisfiable", is(true)))
                .andExpect(jsonPath("$.solutions[0]", aMapWithSize(8)));
    }

    @Test
    void testSolveNQueens_LargeN_UsesMinConflicts() throws Exception {
        // N >= 50 uses min-conflicts algorithm
        String request = """
                {
                    "n": 100
                }
                """;

        mockMvc.perform(post("/api/v1/problems/nqueens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SATISFIABLE")))
                .andExpect(jsonPath("$.satisfiable", is(true)))
                .andExpect(jsonPath("$.metrics.elapsedTimeMs", lessThan(1000)));
    }

    @Test
    void testSolveNQueens_InvalidN_TooSmall() throws Exception {
        String request = """
                {
                    "n": 0
                }
                """;

        mockMvc.perform(post("/api/v1/problems/nqueens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testSolveNQueens_InvalidN_TooLarge() throws Exception {
        String request = """
                {
                    "n": 10001
                }
                """;

        mockMvc.perform(post("/api/v1/problems/nqueens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testSolveNQueensQuick() throws Exception {
        mockMvc.perform(get("/api/v1/problems/nqueens/8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SATISFIABLE")))
                .andExpect(jsonPath("$.satisfiable", is(true)));
    }

    @Test
    void testSolveNQueensQuick_InvalidN_TooLarge() throws Exception {
        // The GET path builds the request by hand, so it must enforce the
        // same bounds as bean validation on the POST path.
        mockMvc.perform(get("/api/v1/problems/nqueens/999999"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testSolveNQueensQuick_InvalidN_TooSmall() throws Exception {
        mockMvc.perform(get("/api/v1/problems/nqueens/0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testSolveCryptarithmetic_SendMoreMoney() throws Exception {
        String request = """
                {
                    "word1": "SEND",
                    "word2": "MORE",
                    "result": "MONEY"
                }
                """;

        mockMvc.perform(post("/api/v1/problems/cryptarithmetic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SATISFIABLE")))
                .andExpect(jsonPath("$.satisfiable", is(true)))
                .andExpect(jsonPath("$.solutions[0].S", is(9)))
                .andExpect(jsonPath("$.solutions[0].E", is(5)))
                .andExpect(jsonPath("$.solutions[0].N", is(6)))
                .andExpect(jsonPath("$.solutions[0].D", is(7)))
                .andExpect(jsonPath("$.solutions[0].M", is(1)))
                .andExpect(jsonPath("$.solutions[0].O", is(0)))
                .andExpect(jsonPath("$.solutions[0].R", is(8)))
                .andExpect(jsonPath("$.solutions[0].Y", is(2)));
    }

    @Test
    void testSolveCryptarithmetic_InvalidWord() throws Exception {
        String request = """
                {
                    "word1": "S3ND",
                    "word2": "MORE",
                    "result": "MONEY"
                }
                """;

        mockMvc.perform(post("/api/v1/problems/cryptarithmetic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testSolveSudoku_Easy() throws Exception {
        String request = """
                {
                    "grid": [
                        [5, 3, 0, 0, 7, 0, 0, 0, 0],
                        [6, 0, 0, 1, 9, 5, 0, 0, 0],
                        [0, 9, 8, 0, 0, 0, 0, 6, 0],
                        [8, 0, 0, 0, 6, 0, 0, 0, 3],
                        [4, 0, 0, 8, 0, 3, 0, 0, 1],
                        [7, 0, 0, 0, 2, 0, 0, 0, 6],
                        [0, 6, 0, 0, 0, 0, 2, 8, 0],
                        [0, 0, 0, 4, 1, 9, 0, 0, 5],
                        [0, 0, 0, 0, 8, 0, 0, 7, 9]
                    ]
                }
                """;

        mockMvc.perform(post("/api/v1/problems/sudoku")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SATISFIABLE")))
                .andExpect(jsonPath("$.satisfiable", is(true)))
                .andExpect(jsonPath("$.solutions[0].grid", hasSize(9)));
    }

    @Test
    void testSolveSudoku_MissingGrid() throws Exception {
        String request = """
                {
                    "timeoutMs": 60000
                }
                """;

        mockMvc.perform(post("/api/v1/problems/sudoku")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testSolveNQueens_WithHeuristics() throws Exception {
        String request = """
                {
                    "n": 8,
                    "variableHeuristic": "DOM_WDEG",
                    "useAC3": true
                }
                """;

        mockMvc.perform(post("/api/v1/problems/nqueens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SATISFIABLE")));
    }

    @Test
    void testSolveNQueens_MultipleSolutions() throws Exception {
        String request = """
                {
                    "n": 8,
                    "maxSolutions": 5
                }
                """;

        mockMvc.perform(post("/api/v1/problems/nqueens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SATISFIABLE")))
                .andExpect(jsonPath("$.solutionCount", greaterThanOrEqualTo(1)));
    }
}
