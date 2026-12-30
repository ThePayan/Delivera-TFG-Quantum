package com.delivera.data.fms.service.matrix;

import java.util.List;

import com.delivera.data.fms.dto.solver.data.Coordinates;

public abstract class BaseDistanceMatrixStrategy implements MatrixStrategy {

    @Override
    public double[][] build(List<Coordinates> coordinates) {

        int size = coordinates.size();

        double[][] matrix =
            new double[size][size];

        for (int i = 0; i < size; i++) {

            for (int j = 0; j < size; j++) {

                if (i == j) {
                    continue;
                }

                matrix[i][j] =
                    distance(
                        coordinates.get(i),
                        coordinates.get(j)
                    );
            }
        }

        return matrix;
    }

    protected abstract double distance(
        Coordinates from,
        Coordinates to
    );

}
