package com.delivera.data.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.delivera.data.fms.dto.solver.validation.SolverValidationReport;
import com.delivera.data.fms.dto.solver.validation.ValidationIssue;
import com.delivera.data.fms.service.solver.SolverRejectedException;

class GlobalExceptionHandlerSolverRejectedTest {

    @Test
    void solverRejectionAnswers422WithTheReport() {
        SolverValidationReport report = new SolverValidationReport("GENETIC", false,
                List.of(new ValidationIssue("CUSTOMER_DEMAND_EXCEEDS_CAPACITY",
                        "Customer C2 demands 120 but the largest vehicle carries 100")),
                List.of(), null);

        ResponseEntity<?> response = new GlobalExceptionHandler()
                .handleSolverRejected(new SolverRejectedException(report));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody()).isEqualTo(report);
    }
}
