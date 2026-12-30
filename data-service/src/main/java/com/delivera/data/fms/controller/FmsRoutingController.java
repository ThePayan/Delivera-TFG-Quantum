package com.delivera.data.fms.controller;

import com.delivera.client.config.properties.SecurityUtils;
import com.delivera.data.fms.dto.solver.info.TypeSolver;
import com.delivera.data.fms.dto.solver.Instance.InstanceCatalog;
import com.delivera.data.fms.dto.solver.cluster.ClusterConfig;
import com.delivera.data.fms.dto.solver.cluster.DbscanResult;
import com.delivera.data.fms.dto.solver.cluster.DeliveryWindow;
import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.context.RoutingSource;
import com.delivera.data.fms.dto.solver.context.RoutingStage;
import com.delivera.data.fms.dto.solver.info.MatrixType;
import com.delivera.data.fms.dto.solver.info.SolverSummary;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;
import com.delivera.data.fms.dto.solver.request.RoutingResponse;
import com.delivera.data.fms.dto.solver.request.SolveClusterRequest;
import com.delivera.data.fms.dto.solver.request.SolveInstanceClusterRequest;
import com.delivera.data.fms.dto.solver.validation.SolverValidationReport;
import com.delivera.data.fms.service.FmsOrchestrator;
import com.delivera.data.fms.service.solver.FmsAvailableSolvers;
import com.delivera.data.fms.service.solver.FmsRoutingService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/fms/routing")
@Tag(name = "FMS Routing", description = "Optimizacion de rutas de flota")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class FmsRoutingController {

    private final FmsRoutingService fmsRoutingService;
    private final SecurityUtils securityUtils;
    private final FmsAvailableSolvers availableSolvers;
    private final FmsOrchestrator orchestrator;

    // TODO: WE ARE NOT USING THIS
   @Operation(summary = "Get user available solvers ",
            description = "Obtain solvers that are contracted by the user")
   @GetMapping("/available/solvers/names")
   public ResponseEntity<Set<String>> availableSolversNames() {
        return ResponseEntity.ok(
            availableSolvers.getAvailableUserSolvers(securityUtils.getCurrentOrgId().toString())
        );

   }

   @Operation(summary = "Get user available solvers ",
            description = "Obtain solvers that are contracted by the user")
   @GetMapping("/available/solvers")
   public ResponseEntity<List<SolverSummary>> availableSolvers() {
        return ResponseEntity.ok(
            availableSolvers.getAvailableSolvers(securityUtils.getCurrentOrgId().toString())
        );

   }



    @Operation(summary = "Get data that will be used to run MD-CVRP solvers ",
            description = "Obtain the related company's data that is used in the MD-CVRP")
    @GetMapping("/data")
    public ResponseEntity<RoutingRequest> data() {
        UUID companyId = securityUtils.getCurrentCompanyId();
        RoutingContext context = RoutingContext.builder()
            .companyId(companyId)
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.ALL)
            .showAllDepots(true)
            .buildMatrix(false)
            .build();
        RoutingRequest response = orchestrator.fetchData(context);
     
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Get data that will be used to run MD-CVRP solvers ",
    description = "Obtain the related company's data that is used in the MD-CVRP using a window")
    @PostMapping("/data")
    public ResponseEntity<RoutingRequest> data(
        @Parameter(description = "Tipo de solver a utilizar (RANDOM o GREEDY)")
        @RequestBody  @Valid DeliveryWindow window
    ) {
        UUID companyId = securityUtils.getCurrentCompanyId();
        RoutingContext context = RoutingContext.builder()
            .companyId(companyId)
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.ALL)
            .showAllDepots(true)
            .buildMatrix(false)
            .deliveryWindow(window)
            .build();

        
        
        RoutingRequest response = orchestrator.fetchData(context);
        return ResponseEntity.ok(response);
    }

    
    @Operation(summary = "Get MD-CVRP benchmarks ",
            description = "Obtain all standard instances in the MD-CVRP")
    @GetMapping("/data/benchmarks")
    public ResponseEntity<InstanceCatalog> benchmarks() {
       
        InstanceCatalog response = fmsRoutingService.getInstanceSummaries();
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Get MD-CVRP benchmarks ",
    description = "Obtain all standard instances in the MD-CVRP")
    @GetMapping("/data/benchmarks/{name}")
    public ResponseEntity<RoutingRequest> benchmarkInstace(@Valid @PathVariable(name = "name") String name) {
        RoutingContext context = RoutingContext.builder()
            .instanceId(name)
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.ALL)
            .buildMatrix(false)
            .build();

        RoutingRequest response = orchestrator.fetchData(context);

        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Get MD-CVRP benchmarks ",
    description = "Obtain all standard instances in the MD-CVRP")
    @PostMapping ("/cluster/benchmarks/{name}")
    public ResponseEntity<DbscanResult> clsuterbenchmarkInstace(
        @Valid @PathVariable(name = "name") String name,
        @RequestBody ClusterConfig config
    ) {
        RoutingContext context = RoutingContext.builder()
            .instanceId(name)
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.ALL)
            .buildMatrix(true)
            .matrixType(MatrixType.EUCLIDEAN)
            .build();
  
        DbscanResult response = orchestrator.executeCluster(config, context);

        return ResponseEntity.ok(response);
    }


    @Operation(summary = "Get data that will be used to run MD-CVRP solvers ",
            description = "Obtain the related company's data that is used in the MD-CVRP")
    @PostMapping("/cluster")
    public ResponseEntity<DbscanResult> cluster(
            @Parameter(description = "Tipo de solver a utilizar (RANDOM o GREEDY)")
            @RequestParam(defaultValue = "GREEDY") TypeSolver solverType,
            @RequestBody ClusterConfig config
    ) {
        config.setWindow( 
            config.getWindow() != null ? 
                config.getWindow() : 
                DeliveryWindow.allOrders()
        );
        UUID companyId = securityUtils.getCurrentCompanyId();

        RoutingContext context = RoutingContext.builder()
            .companyId(companyId)
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.ALL)
            .buildMatrix(true)
            .matrixType(MatrixType.HAVERSINE)
            .deliveryWindow(config.getWindow())
            .build();

        DbscanResult response = orchestrator.executeCluster(config, context);

        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Analizar un grupo de la empresa sin resolverlo",
    description = "Pide al solver indicado su analisis previo de los clientes y depositos " +
            "enviados, sin resolver rutas. Solo lo ofrecen los solvers cuyo motor lo declara " +
            "(QISKIT y DWAVE: filtro de viabilidad cuantica).")
    @PostMapping("/analyze/cluster")
    public ResponseEntity<Map<String, Object>> analyzeCluster(
        @Parameter(description = "Solver cuyo analisis se pide (QISKIT o DWAVE)")
        @RequestParam(defaultValue = "QISKIT") TypeSolver solverType,
        @RequestBody SolveClusterRequest request
    ) {
        UUID companyId = securityUtils.getCurrentCompanyId();

        RoutingContext context = RoutingContext.builder()
            .companyId(companyId)
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.SUBSET)
            .customerIds(request.getCustomers())
            .depotIds(request.getDepots())
            .solverType(solverType)
            .buildMatrix(true)
            .matrixType(MatrixType.HAVERSINE)
            .build();

        Map<String, Object> response = orchestrator.analyze(context);

        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Analizar un grupo de una instancia benchmark sin resolverlo",
    description = "Igual que /analyze/cluster, sobre los clientes y depositos indicados de una " +
            "instancia benchmark.")
    @PostMapping("/analyze/benchmarks/{name}/cluster")
    public ResponseEntity<Map<String, Object>> analyzeInstanceCluster(
        @Parameter(description = "Solver cuyo analisis se pide (QISKIT o DWAVE)")
        @RequestParam(defaultValue = "QISKIT") TypeSolver solverType,
        @RequestBody SolveInstanceClusterRequest request,
        @Valid @PathVariable(name = "name") String name
    ) {
        RoutingContext context = RoutingContext.builder()
            .instanceId(name)
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.SUBSET)
            .benchmarkCustomerIds(request.getCustomers())
            .benchmarkDepotIds(request.getDepots())
            .solverType(solverType)
            .buildMatrix(true)
            .matrixType(MatrixType.EUCLIDEAN)
            .build();
        Map<String, Object> response = orchestrator.analyze(context);
        return ResponseEntity.ok(response);
        /* 
        return ResponseEntity.ok(fmsRoutingService.analyzeForInstance(
            name,
            request.getCustomers(),
            request.getDepots(),
            solverType
        ));*/
    }

    @Operation(summary = "Comprobar si un solver puede resolver un grupo de la empresa",
    description = "Construye el mismo problema que /solve/cluster y pregunta al FMS si el solver " +
            "puede resolverlo con esos parametros, sin resolverlo (DI-20). Responde 200 con el " +
            "informe sea cual sea el veredicto; los solvers cuanticos anaden su analisis en engine.")
    @ApiResponse(responseCode = "200", description = "Informe de validacion")
    @PostMapping("/validate/cluster")
    public ResponseEntity<SolverValidationReport> validateCluster(
        @Parameter(description = "Solver que se comprueba")
        @RequestParam(defaultValue = "GREEDY") TypeSolver solverType,
        @RequestBody SolveClusterRequest request
    ) {
        RoutingContext context = RoutingContext.builder()
            .companyId(securityUtils.getCurrentCompanyId())
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.SUBSET)
            .customerIds(request.getCustomers())
            .depotIds(request.getDepots())
            .solverType(solverType)
            .buildMatrix(true)
            .matrixType(MatrixType.HAVERSINE)
            .parameters(request.getParameters())
            .build();
        return ResponseEntity.ok(orchestrator.validate(context));
    }

    @Operation(summary = "Comprobar si un solver puede resolver un grupo de una instancia benchmark",
    description = "Igual que /validate/cluster, sobre los clientes y depositos indicados de una " +
            "instancia benchmark.")
    @ApiResponse(responseCode = "200", description = "Informe de validacion")
    @PostMapping("/validate/benchmarks/{name}/cluster")
    public ResponseEntity<SolverValidationReport> validateInstanceCluster(
        @Parameter(description = "Solver que se comprueba")
        @RequestParam(defaultValue = "GREEDY") TypeSolver solverType,
        @RequestBody SolveInstanceClusterRequest request,
        @Valid @PathVariable(name = "name") String name
    ) {
        RoutingContext context = RoutingContext.builder()
            .instanceId(name)
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.SUBSET)
            .benchmarkCustomerIds(request.getCustomers())
            .benchmarkDepotIds(request.getDepots())
            .solverType(solverType)
            .buildMatrix(true)
            .matrixType(MatrixType.EUCLIDEAN)
            .parameters(request.getParameters())
            .build();
        return ResponseEntity.ok(orchestrator.validate(context));
    }

    @Operation(summary = "Resolver rutas de la empresa",
    description = "Resuelve el problema de ruteo de vehiculos para la empresa autenticada. " +
            "Obtiene depositos, ordenes pendientes y vehiculos de la base de datos, " +
            "construye el problema y lo envia al FMS Routing Service para su optimizacion.")
    @ApiResponse(responseCode = "200", description = "Rutas calculadas")
    @ApiResponse(responseCode = "422", description = "El solver no puede resolver el problema con esos " +
            "parametros; el cuerpo trae los motivos en errors",
            content = @Content(schema = @Schema(implementation = SolverValidationReport.class)))
    @PostMapping("/solve/cluster")
    public ResponseEntity<RoutingResponse> solveCluster(
        @Parameter(description = "Tipo de solver a utilizar (RANDOM o GREEDY)")
        @RequestParam(defaultValue = "GREEDY") TypeSolver solverType,
        @RequestBody  SolveClusterRequest request
    ) {
 
        UUID companyId = securityUtils.getCurrentCompanyId();
        RoutingContext context = RoutingContext.builder()
            .companyId(companyId)
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.SUBSET)
            .customerIds(request.getCustomers())
            .depotIds(request.getDepots())
            .solverType(solverType)
            .buildMatrix(true)
            .matrixType(MatrixType.HAVERSINE)
            .parameters(request.getParameters())
            .build();
        RoutingResponse response = orchestrator.executeSolver(context);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Resolver rutas de la empresa",
    description = "Resuelve el problema de ruteo de vehiculos para la empresa autenticada. " +
            "Obtiene depositos, ordenes pendientes y vehiculos de la base de datos, " +
            "construye el problema y lo envia al FMS Routing Service para su optimizacion.")
    @ApiResponse(responseCode = "200", description = "Rutas calculadas")
    @ApiResponse(responseCode = "422", description = "El solver no puede resolver el problema con esos " +
            "parametros; el cuerpo trae los motivos en errors",
            content = @Content(schema = @Schema(implementation = SolverValidationReport.class)))
    @PostMapping("/solve/benchmarks/{name}/cluster")
    public ResponseEntity<RoutingResponse> solveInstanceCluster(
        @Parameter(description = "Tipo de solver a utilizar (RANDOM o GREEDY)")
        @RequestParam(defaultValue = "GREEDY") TypeSolver solverType,
        @RequestBody  SolveInstanceClusterRequest request,
        @Valid @PathVariable(name = "name") String name
    ) {
        RoutingContext context = RoutingContext.builder()
        .instanceId(name)
        .source(RoutingSource.BENCHMARK)
        .stage(RoutingStage.SUBSET)
        .benchmarkCustomerIds(request.getCustomers())
        .benchmarkDepotIds(request.getDepots())
        .solverType(solverType)
        .buildMatrix(true)
        .matrixType(MatrixType.EUCLIDEAN)
        .parameters(request.getParameters())
        .build();
     
        RoutingResponse response = orchestrator.executeSolver(context);
        return ResponseEntity.ok(response);
    }


}
