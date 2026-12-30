package com.delivera.fms.routing.config;

import com.delivera.fms.routing.dto.ValidationIssue;
import com.delivera.fms.routing.dto.ValidationReport;

import java.util.stream.Collectors;

/**
 * Se lanza cuando el solver no puede resolver el problema tal como llega. Lleva el
 * informe completo, que se devuelve como cuerpo de la respuesta 422.
 */
public class SolverValidationException extends RuntimeException {

    private final transient ValidationReport report;

    public SolverValidationException(ValidationReport report) {
        super(report.errors().stream().map(ValidationIssue::message).collect(Collectors.joining("; ")));
        this.report = report;
    }

    public ValidationReport report() {
        return report;
    }
}
