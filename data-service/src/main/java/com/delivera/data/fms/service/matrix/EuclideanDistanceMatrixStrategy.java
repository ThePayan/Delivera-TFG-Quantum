package com.delivera.data.fms.service.matrix;

import org.springframework.stereotype.Component;

import com.delivera.data.fms.dto.solver.data.Coordinates;
import com.delivera.data.fms.dto.solver.info.MatrixType;

@Component
public class EuclideanDistanceMatrixStrategy extends BaseDistanceMatrixStrategy {

    @Override
    protected double distance(Coordinates from, Coordinates to) {

        double dx = from.getLng() - to.getLng();

        double dy = from.getLat() - to.getLat();

        return Math.sqrt(dx * dx + dy * dy);
    }

    @Override
    public MatrixType getType() {
        return MatrixType.EUCLIDEAN;
    }

    

}
