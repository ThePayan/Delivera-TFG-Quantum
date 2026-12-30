package com.delivera.data.fms.service.matrix;

import java.util.List;
import java.util.Map;

import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.delivera.data.fms.dto.solver.info.MatrixType;

@Component
public class MatrixFactory {

    private final Map<MatrixType, MatrixStrategy> strategies;

    public MatrixFactory(List<MatrixStrategy> strategies) {

        this.strategies = strategies.stream()
            .collect(Collectors.toMap(
                MatrixStrategy::getType,
                Function.identity()
            ));
    }

    public MatrixStrategy get(MatrixType type) {

        MatrixStrategy strategy = strategies.get(type);
    
        if (strategy == null) {
            throw new IllegalArgumentException(
                "No MatrixStrategy registered for type: " + type
            );
        }
    
        return strategy;
    }
      
}