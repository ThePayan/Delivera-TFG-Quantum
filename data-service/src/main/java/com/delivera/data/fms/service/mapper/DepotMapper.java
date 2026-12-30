package com.delivera.data.fms.service.mapper;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

import com.delivera.data.depot.dto.RoutableUnit;
import com.delivera.data.fms.dto.solver.data.DepotDto;

@Component
public class DepotMapper {

    public List<DepotDto> toDto(
        List<RoutableUnit> depots,
        Set<String> validDepots,
        boolean showAll,
        AtomicInteger index
    ) {

        return depots.stream()
            .filter(depot ->
                showAll ||
                validDepots.contains(depot.getId().toString())
            )
            .map(depot -> new DepotDto(
                depot.getId().toString(),
                depot.getLat().doubleValue(),
                depot.getLgn().doubleValue(),
                index.getAndIncrement()
            ))
            .toList();
    }

}