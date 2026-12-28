package com.delivera.data.fms.service.dataProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.delivera.data.fms.dto.solver.Instance.InstanceDetail;
import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.context.RoutingSource;
import com.delivera.data.fms.dto.solver.context.RoutingStage;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.data.VehicleProjection;
import com.delivera.data.fms.service.solver.SolverClient;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
public class BenchmarkRoutingContextProviderTest {

    @Spy
    @InjectMocks
    private BenchmarkRoutingContextProvider provider;

    @Mock
    private SolverClient client;

    private RoutingContext contextSubset;

    private RoutingContext contextAll;

    @BeforeEach 
    void setup() {

        contextSubset = RoutingContext.builder()
                    .source(RoutingSource.BENCHMARK)
                    .stage(RoutingStage.SUBSET)
                    .instanceId("P01")
                    .benchmarkDepotIds(Set.of("1"))
                    .benchmarkCustomerIds(Set.of("10"))
                    .build();
        contextAll = RoutingContext.builder()
                    .source(RoutingSource.BENCHMARK)
                    .stage(RoutingStage.ALL)
                    .instanceId("P01")
                    .build();
    }


    // ================ VALIDATE ======================
    @Test
    void validate_emptyContext() {
        RoutingContext context = RoutingContext.builder().build();

        IllegalArgumentException ex = assertThrows(
            IllegalArgumentException.class,
            () -> provider.validate(context)
        );

        assertThat(ex.getMessage()).contains("THE SOURCE DOESN'T MATCH WITH THE CONTEXT:");
        assertThat(ex.getMessage()).contains("AN INSTANCE ID IS REQUIRED");
        assertThat(ex.getMessage()).contains("STAGE IS REQUIRED");
    }

    @Test
    void validate_emptyContextWithSubsetStage() {
        RoutingContext context = RoutingContext.builder().stage(RoutingStage.SUBSET).build();

        IllegalArgumentException ex = assertThrows(
            IllegalArgumentException.class,
            () -> provider.validate(context)
        );

        assertThat(ex.getMessage()).contains("THE SOURCE DOESN'T MATCH WITH THE CONTEXT:");
        assertThat(ex.getMessage()).contains("AN INSTANCE ID IS REQUIRED");
        assertThat(ex.getMessage()).contains(": DEPOT IDS MUST NOT BE NULL");
        assertThat(ex.getMessage()).contains(": CUSTOMER IDS MUST NOT BE NULL");
    }

    @Test
    void validate_validSubsetContext() {

       
        assertDoesNotThrow(
            () -> provider.validate(contextSubset)
        );
    }

    @Test
    void validate_validAllContext() {

        assertDoesNotThrow(
            () -> provider.validate(contextAll)
        );
    }


    // ================ ENRICH ======================

    @Test
    void enrich_chooseAll() {
      
        when(client.getInstanceById(any())).thenReturn(
            new InstanceDetail(null, List.of(), List.of(), List.of())
        );

        provider.enrich(contextAll);

        verify(provider).getNotClusteredContext(contextAll);

        verify(provider, never()).getClusteredContext(contextAll);

        verify(client).getInstanceById(contextAll.getInstanceId());

    }

    @Test
    void enrich_chooseSUBSET() {
      
        when(client.getInstanceById(any())).thenReturn(
            new InstanceDetail(null, List.of(), List.of(), List.of())
        );

        provider.enrich(contextSubset);

        verify(provider).getNotClusteredContext(contextSubset); // IT'S USED BY "getClusteredContext"

        verify(provider).getClusteredContext(contextSubset);

        verify(client).getInstanceById(contextSubset.getInstanceId());

    }

    @Test
    void enrich_throwsException() {
        RoutingContext context = RoutingContext.builder().build();
      
        assertThrows(IllegalArgumentException.class, () -> provider.enrich(context));
    }

    // ================ getNotClusteredContext ======================
    

    @Test
    void getNotClusteredContext_shouldLoadAllInstanceData() {

        DepotDto depot = new DepotDto(
            "D1",
            40.0,
            -3.0,
            0
        );

        CustomerDto customer = new CustomerDto(
            "C1",
            1,
            40.1,
            -3.1,
            1
        );

        VehicleProjection vehicle = new VehicleProjection(
            "V1",
            100,
            "D1"
        );

        InstanceDetail detail = new InstanceDetail(
            null,
            List.of(depot),
            List.of(customer),
            List.of(vehicle)
        );

        when(client.getInstanceById("P01"))
            .thenReturn(detail);

        RoutingContext result =
            provider.getNotClusteredContext(contextAll);

        verify(client).getInstanceById("P01");

        assertThat(result.getDepots())
            .containsExactly(depot);

        assertThat(result.getCustomers())
            .containsExactly(customer);

        assertThat(result.getVehicles())
            .containsExactly(vehicle);

        assertThat(result)
            .isSameAs(contextAll);
    }

    @Test
    void getClusteredContext_shouldFilterSelectedData() {

        // ARRANGE

        List<DepotDto> depots = List.of(
            new DepotDto("D1", 40.0, -3.0, 0),
            new DepotDto("D2", 41.0, -4.0, 1),
            new DepotDto("D3", 42.0, -5.0, 2)
        );

        List<CustomerDto> customers = List.of(
            new CustomerDto("C1", 1, 40.1, -3.1, 3),
            new CustomerDto("C2", 1, 41.1, -4.1, 4),
            new CustomerDto("C3", 1, 42.1, -5.1, 5),
            new CustomerDto("C4", 1, 43.1, -6.1, 6)
        );

        List<VehicleProjection> vehicles = List.of(
            new VehicleProjection("V1", 100, "D1"),
            new VehicleProjection("V2", 100, "D2"),
            new VehicleProjection("V3", 100, "D3")
        );

        InstanceDetail detail = new InstanceDetail(
            null,
            depots,
            customers,
            vehicles
        );

        when(client.getInstanceById("P01"))
            .thenReturn(detail);

        RoutingContext context = RoutingContext.builder()
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.SUBSET)
            .instanceId("P01")
            .benchmarkDepotIds(Set.of("D2"))
            .benchmarkCustomerIds(Set.of("C1", "C3"))
            .build();

        // ACT

        RoutingContext result = provider.enrich(context);

        // ASSERT

        assertThat(result.getDepots())
            .extracting(DepotDto::id)
            .containsExactly("D2");

        assertThat(result.getCustomers())
            .extracting(CustomerDto::id)
            .containsExactly("C1", "C3");

        assertThat(result.getVehicles())
            .extracting(VehicleProjection::getId)
            .containsExactly("V2");

        // MATRIX INDEX

        assertThat(result.getDepots())
            .extracting(DepotDto::matrixIndex)
            .containsExactly(0);

        assertThat(result.getCustomers())
            .extracting(CustomerDto::matrixIndex)
            .containsExactly(1, 2);

        // VERIFY

        verify(client).getInstanceById("P01");
    }

    @Test
    void enrich_shouldKeepDurationsBetweenTheInstanceAndTheSolver() throws Exception {
        // Se parte del JSON del FMS y se mira el JSON que se le devuelve: si un DTO no
        // declara el campo, Jackson lo descarta sin avisar.
        ObjectMapper json = new ObjectMapper();
        String instance = """
            {"depots": [{"id": "D1", "lat": 1.0, "lng": 1.0, "matrixIndex": 0, "maxDuration": 310.0}],
             "customers": [{"id": "C1", "demand": 1, "lat": 2.0, "lng": 2.0, "matrixIndex": 1, "serviceDuration": 25.0}],
             "vehicles": []}""";
        when(client.getInstanceById("P01"))
            .thenReturn(json.readerFor(InstanceDetail.class)
                .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .readValue(instance));

        for (RoutingStage stage : List.of(RoutingStage.ALL, RoutingStage.SUBSET)) {
            RoutingContext result = provider.enrich(RoutingContext.builder()
                .source(RoutingSource.BENCHMARK)
                .stage(stage)
                .instanceId("P01")
                .benchmarkDepotIds(Set.of("D1"))
                .benchmarkCustomerIds(Set.of("C1"))
                .build());

            assertThat(json.valueToTree(result.getDepots()).at("/0/maxDuration").asDouble()).isEqualTo(310.0);
            assertThat(json.valueToTree(result.getCustomers()).at("/0/serviceDuration").asDouble()).isEqualTo(25.0);
        }
    }

    @Test
    void getClusteredContext_shouldHandleUnknownIds() {

        // ARRANGE

        List<DepotDto> depots = List.of(
            new DepotDto("D1", 40.0, -3.0, 0),
            new DepotDto("D2", 41.0, -4.0, 1)
        );

        List<CustomerDto> customers = List.of(
            new CustomerDto("C1", 1, 40.1, -3.1, 2),
            new CustomerDto("C2", 1, 41.1, -4.1, 3)
        );

        List<VehicleProjection> vehicles = List.of(
            new VehicleProjection("V1", 100, "D1"),
            new VehicleProjection("V2", 100, "D2")
        );

        InstanceDetail detail = new InstanceDetail(
            null,
            depots,
            customers,
            vehicles
        );

        when(client.getInstanceById("P01"))
            .thenReturn(detail);

        RoutingContext context = RoutingContext.builder()
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.SUBSET)
            .instanceId("P01")
            .benchmarkDepotIds(Set.of("D99"))
            .benchmarkCustomerIds(Set.of("C99"))
            .build();

        // ACT

        RoutingContext result = provider.enrich(context);

        // ASSERT

        assertThat(result.getDepots()).isEmpty();

        assertThat(result.getCustomers()).isEmpty();

        assertThat(result.getVehicles()).isEmpty();

        verify(client).getInstanceById("P01");
    }

    @Test
    void getNotClusteredContext_shouldPropagateClientException() {

        // ARRANGE
        RuntimeException clientException =
            new RuntimeException("Benchmark instance not found");

        when(client.getInstanceById("P01"))
            .thenThrow(clientException);

        // ACT
        RuntimeException exception = assertThrows(
            RuntimeException.class,
            () -> provider.getNotClusteredContext(contextAll)
        );

        // ASSERT
        assertThat(exception)
            .isSameAs(clientException);

        verify(client).getInstanceById("P01");
    }

}
