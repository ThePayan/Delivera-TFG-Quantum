package com.delivera.fms.routing.service;

import com.delivera.fms.routing.dto.ValidationIssue;

import java.util.List;
import java.util.Map;

/**
 * Resultado de comprobar los parametros recibidos contra los metadatos de un solver.
 *
 * @param effective parametros completos con los valores por defecto; solo incluye los validos
 * @param errors    problemas que impiden ejecutar el solver
 * @param warnings  problemas que no lo impiden, como un parametro no declarado
 */
public record ParameterCheck(Map<String, Object> effective,
                             List<ValidationIssue> errors,
                             List<ValidationIssue> warnings) {
}
