package com.delivera.data.fms.service.solver;

import java.util.stream.Collectors;

import com.delivera.data.fms.dto.solver.validation.SolverValidationReport;
import com.delivera.data.fms.dto.solver.validation.ValidationIssue;

/** El gateway se ha negado a resolver el problema con ese solver; el informe dice por que. */
public class SolverRejectedException extends RuntimeException {

    private final transient SolverValidationReport report;

    public SolverRejectedException(SolverValidationReport report) {
        super(report.errors().stream()
                .map(ValidationIssue::message)
                .collect(Collectors.joining("; ")));
        this.report = report;
    }

    public SolverValidationReport report() {
        return report;
    }
}
