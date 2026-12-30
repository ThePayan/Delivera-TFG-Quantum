package com.delivera.fms.routing.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.delivera.fms.routing.config.SolverNotFoundException;
import com.delivera.fms.routing.config.SolverValidationException;
import com.delivera.fms.routing.dto.TypeSolver;
import com.delivera.fms.routing.dto.ValidationIssue;
import com.delivera.fms.routing.dto.ValidationReport;
import com.delivera.fms.routing.service.EngineDispatcher;
import com.delivera.fms.routing.service.SolverValidator;

/** /validate y el rechazo previo de /solve, con el validador y el despachador simulados. */
@WebMvcTest(RoutingController.class)
class RoutingControllerValidationTest {

    private static final String REQUEST = """
            {"problemId":"P",
             "depots":[{"id":"D1","lat":0.0,"lng":0.0,"matrixIndex":0}],
             "customers":[{"id":"C1","demand":10,"lat":1.0,"lng":1.0,"matrixIndex":1}],
             "vehicles":[{"id":"V1","capacity":100,"startDepotId":"D1"}],
             "distanceMatrix":%s,
             "solverType":"GREEDY"}""";

    private static final String CONSISTENT = REQUEST.formatted("[[0,1],[1,0]]");

    @Autowired
    private MockMvc mvc;

    @MockBean
    private SolverValidator validator;

    @MockBean
    private EngineDispatcher dispatcher;

    @Test
    void validateAnswers200WithTheReport() throws Exception {
        when(validator.validate(any(), eq(true))).thenReturn(report(
                List.of(new ValidationIssue(ValidationIssue.PARAMETER_OUT_OF_RANGE, "too big")), List.of()));

        mvc.perform(post("/api/v1/fms/routing/validate").contentType(MediaType.APPLICATION_JSON).content(CONSISTENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solvable").value(false))
                .andExpect(jsonPath("$.errors[0].code").value(ValidationIssue.PARAMETER_OUT_OF_RANGE));

        verify(validator).validate(any(), eq(true));
    }

    @Test
    void validateRejectsAnInconsistentMatrix() throws Exception {
        mvc.perform(post("/api/v1/fms/routing/validate").contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST.formatted("[[0,1,2],[1,0,2],[2,2,0]]")))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(validator);
    }

    @Test
    void validateOfADisabledSolverIs404() throws Exception {
        when(validator.validate(any(), eq(true))).thenThrow(new SolverNotFoundException("Solver GREEDY is not registered"));

        mvc.perform(post("/api/v1/fms/routing/validate").contentType(MediaType.APPLICATION_JSON).content(CONSISTENT))
                .andExpect(status().isNotFound());
    }

    @Test
    void solveWithErrorsIs422AndDoesNotDispatch() throws Exception {
        doThrow(new SolverValidationException(report(
                List.of(new ValidationIssue(ValidationIssue.CUSTOMER_DEMAND_EXCEEDS_CAPACITY, "C1")), List.of())))
                .when(validator).requireSolvable(any());

        mvc.perform(post("/api/v1/fms/routing/solve").contentType(MediaType.APPLICATION_JSON).content(CONSISTENT))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.solvable").value(false))
                .andExpect(jsonPath("$.errors[0].code").value(ValidationIssue.CUSTOMER_DEMAND_EXCEEDS_CAPACITY));

        verify(dispatcher, never()).dispatch(any());
    }

    @Test
    void solveDispatchesWhenTheValidatorDoesNotObject() throws Exception {
        mvc.perform(post("/api/v1/fms/routing/solve").contentType(MediaType.APPLICATION_JSON).content(CONSISTENT))
                .andExpect(status().isOk());

        verify(validator).requireSolvable(any());
        verify(dispatcher).dispatch(any());
    }

    private static ValidationReport report(List<ValidationIssue> errors, List<ValidationIssue> warnings) {
        return ValidationReport.of(TypeSolver.GREEDY, errors, warnings, null);
    }
}
