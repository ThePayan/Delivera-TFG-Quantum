package com.delivera.data.fms.dto.solver.context;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.delivera.data.fms.dto.solver.cluster.DeliveryWindow;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.data.VehicleProjection;
import com.delivera.data.fms.dto.solver.info.MatrixType;
import com.delivera.data.fms.dto.solver.info.TypeSolver;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class RoutingContext {

    // SOURCE DATA
    private UUID companyId;

    private String instanceId;

    private RoutingSource source;

    private RoutingStage stage; 

    // FILTERS

    private Set<UUID> customerIds;

    private Set<UUID> depotIds;

    private Set<String> benchmarkCustomerIds;

    private Set<String> benchmarkDepotIds;

    // CONFIGURATION

    private TypeSolver solverType;

    private MatrixType matrixType;

    private boolean buildMatrix;

    private DeliveryWindow deliveryWindow;

    private boolean showAllDepots;

    // PROBLEM DATA

    private List<DepotDto> depots;

    private List<CustomerDto> customers;

    private List<VehicleProjection> vehicles;

    // MATRICES

    private double[][] matrix;

    // PARAMS 

    private Map<String,Object> parameters;
}
