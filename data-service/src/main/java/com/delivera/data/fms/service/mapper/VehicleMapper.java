package com.delivera.data.fms.service.mapper;

import java.util.List;

import org.springframework.stereotype.Component;

import com.delivera.data.fms.dto.solver.data.VehicleDto;
import com.delivera.data.fms.dto.solver.data.VehicleProjection;

@Component
public class VehicleMapper {

    public List<VehicleProjection> toProjection(List<VehicleDto> vehicles) {
        return vehicles.stream()
            .map(vehicle -> new VehicleProjection(
                vehicle.getId().toString(),
                vehicle.getCapacity(),
                vehicle.getStartDepotId().toString()
            ))
            .toList();
    }
}
