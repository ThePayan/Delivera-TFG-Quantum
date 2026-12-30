package com.delivera.data.fms.service.matrix;

import java.util.List;

import com.delivera.data.fms.dto.solver.data.Coordinates;
import com.delivera.data.fms.dto.solver.info.MatrixType;

public interface MatrixStrategy {

    MatrixType getType();

    double[][] build(List<Coordinates> coordinates);

}
