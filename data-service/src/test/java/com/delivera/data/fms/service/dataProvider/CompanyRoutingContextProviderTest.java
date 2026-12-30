package com.delivera.data.fms.service.dataProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.delivera.data.depot.repository.OperationalUnitRepository;
import com.delivera.data.fms.dto.solver.cluster.DeliveryWindow;
import com.delivera.data.fms.dto.solver.context.RoutingConstants;
import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.context.RoutingSource;
import com.delivera.data.fms.dto.solver.context.RoutingStage;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.service.mapper.CustomerMapper;
import com.delivera.data.fms.service.mapper.DepotMapper;
import com.delivera.data.fms.service.mapper.VehicleMapper;
import com.delivera.data.order.model.OrderStatus;
import com.delivera.data.order.repository.OrderRepository;
import com.delivera.data.vehicle.repository.VehicleRepository;

import com.delivera.data.depot.dto.RoutableUnit;
import com.delivera.data.order.dto.RoutableOrder;
import com.delivera.data.fms.dto.solver.data.VehicleDto;

import java.math.BigDecimal;

@ExtendWith(MockitoExtension.class)
class CompanyRoutingContextProviderTest {

    @Spy
    @InjectMocks
    private CompanyRoutingContextProvider provider;

    @Mock
    private OperationalUnitRepository unitRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Spy
    private VehicleMapper vehicleMapper = new VehicleMapper();

    @Spy
    private DepotMapper depotMapper = new DepotMapper();

    @Spy
    private CustomerMapper customerMapper = new CustomerMapper();

    private UUID companyId;
    private UUID depotId;
    private UUID customerId;

    private RoutingContext contextAll;
    private RoutingContext contextSubset;

    @BeforeEach
    void setup() {

        companyId = UUID.randomUUID();
        depotId = UUID.randomUUID();
        customerId = UUID.randomUUID();

        contextAll = RoutingContext.builder()
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.ALL)
            .companyId(companyId)
            .build();

        contextSubset = RoutingContext.builder()
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.SUBSET)
            .companyId(companyId)
            .depotIds(Set.of(depotId))
            .customerIds(Set.of(customerId))
            .build();
    }

    // ================= VALIDATE =================

    @Test
    void validate_emptyContext() {

        RoutingContext context =
            RoutingContext.builder().build();

        IllegalArgumentException ex = assertThrows(
            IllegalArgumentException.class,
            () -> provider.validate(context)
        );

        assertThat(ex.getMessage())
            .contains("THE SOURCE DOESN'T MATCH WITH THE CONTEXT");

        assertThat(ex.getMessage())
            .contains("A COMPANY ID IS REQUIRED");

        assertThat(ex.getMessage())
            .contains("STAGE IS REQUIRED");
    }

    @Test
    void validate_emptyContextWithSubsetStage() {

        RoutingContext context = RoutingContext.builder()
            .stage(RoutingStage.SUBSET)
            .build();

        IllegalArgumentException ex = assertThrows(
            IllegalArgumentException.class,
            () -> provider.validate(context)
        );

        assertThat(ex.getMessage())
            .contains("A COMPANY ID IS REQUIRED");

        assertThat(ex.getMessage())
            .contains("DEPOT IDS MUST NOT BE NULL");

        assertThat(ex.getMessage())
            .contains("CUSTOMER IDS MUST NOT BE NULL");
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

    @Test
    void validate_wrongSource() {

        RoutingContext context = RoutingContext.builder()
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.ALL)
            .companyId(companyId)
            .build();

        IllegalArgumentException ex = assertThrows(
            IllegalArgumentException.class,
            () -> provider.validate(context)
        );

        assertThat(ex.getMessage())
            .contains("THE SOURCE DOESN'T MATCH WITH THE CONTEXT");
    }

    // ================= ENRICH =================

    @Test
    void enrich_chooseAll() {

        mockEmptyAllData();

        provider.enrich(contextAll);

        verify(provider).getNotClusteredContext(contextAll);

        verify(provider, never())
            .getClusteredContext(any());

        verify(vehicleRepository)
            .findDTOsByCompanyId(companyId);

        verify(unitRepository)
            .findRotubleUnitsByCompanyId(companyId);
    }

    @Test
    void enrich_chooseSubset() {

        mockEmptySubsetData();

        provider.enrich(contextSubset);

        verify(provider).getClusteredContext(contextSubset);

        verify(provider, never())
            .getNotClusteredContext(any());

        verify(vehicleRepository)
            .retrieveDTOsByCompanyIdInSelectedDepots(
                companyId,
                Set.of(depotId)
            );

        verify(unitRepository)
            .retrieveDepotsByCompanyId(
                companyId,
                Set.of(depotId)
            );
    }

    @Test
    void enrich_throwsException() {

        RoutingContext context =
            RoutingContext.builder().build();

        assertThrows(
            IllegalArgumentException.class,
            () -> provider.enrich(context)
        );
    }

    // ================= ALL =================

    @Test
    void getNotClusteredContext_shouldLoadEmptyData() {

        mockEmptyAllData();

        RoutingContext result =
            provider.getNotClusteredContext(contextAll);

        assertThat(result.getDepots()).isEmpty();
        assertThat(result.getCustomers()).isEmpty();
        assertThat(result.getVehicles()).isEmpty();

        assertThat(result).isSameAs(contextAll);
    }

    @Test
    void getNotClusteredContext_shouldUseDefaultWindow() {

        mockEmptyAllData();

        provider.getNotClusteredContext(contextAll);

        verify(orderRepository).searchRoutableOrders(
            eq(companyId),
            anyBoolean(),
            anyBoolean(),
            eq(RoutingConstants.MIN_DATE),
            eq(RoutingConstants.MAX_DATE),
            eq(Set.of(
                OrderStatus.PENDING,
                OrderStatus.IN_TRANSIT
            ))
        );
    }

    @Test
    void getNotClusteredContext_shouldUseProvidedWindow() {

        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-01-31T23:59:59Z");

        DeliveryWindow window = new DeliveryWindow();
        window.setFromDate(from);
        window.setToDate(to);

        contextAll.setDeliveryWindow(window);

        mockEmptyAllData();

        provider.getNotClusteredContext(contextAll);

        verify(orderRepository).searchRoutableOrders(
            eq(companyId),
            eq(window.isIncludeNullsFromDate()),
            eq(window.isIncludeNullsToDate()),
            eq(from),
            eq(to),
            eq(Set.of(
                OrderStatus.PENDING,
                OrderStatus.IN_TRANSIT
            ))
        );
    }

    @Test
    void getNotClusteredContext_shouldRespectShowAllDepots() {

        contextAll.setShowAllDepots(true);

        mockEmptyAllData();

        provider.getNotClusteredContext(contextAll);

        verify(depotMapper).toDto(
            anyList(),
            anySet(),
            eq(true),
            any()
        );
    }

    @Test
    void getNotClusteredContext_shouldExcludeUnusableDepots() {

        contextAll.setShowAllDepots(false);

        mockEmptyAllData();

        provider.getNotClusteredContext(contextAll);

        verify(depotMapper).toDto(
            anyList(),
            anySet(),
            eq(false),
            any()
        );
    }

    // ================= SUBSET =================

    @Test
    void getClusteredContext_shouldUseSelectedIds() {

        mockEmptySubsetData();

        RoutingContext result =
            provider.getClusteredContext(contextSubset);

        verify(vehicleRepository)
            .retrieveDTOsByCompanyIdInSelectedDepots(
                companyId,
                Set.of(depotId)
            );

        verify(unitRepository)
            .retrieveDepotsByCompanyId(
                companyId,
                Set.of(depotId)
            );

        verify(orderRepository)
            .retrieveSelectedClientsByCompanyIdAndStatus(
                companyId,
                Set.of(
                    OrderStatus.PENDING,
                    OrderStatus.IN_TRANSIT
                ),
                Set.of(customerId)
            );

        assertThat(result.getDepots()).isEmpty();
        assertThat(result.getCustomers()).isEmpty();
        assertThat(result.getVehicles()).isEmpty();
    }

    @Test
    void getClusteredContext_shouldIgnoreShowAllDepots() {

        contextSubset.setShowAllDepots(true);

        mockEmptySubsetData();

        provider.getClusteredContext(contextSubset);

        verify(depotMapper).toDto(
            anyList(),
            anySet(),
            eq(false),
            any()
        );
    }

    @Test
    void getNotClusteredContext_shouldFilterDepotsWithoutVehicles() {

        // ARRANGE

        UUID d1 = UUID.randomUUID();
        UUID d2 = UUID.randomUUID();
        UUID d3 = UUID.randomUUID();

        RoutableUnit depot1 = mock(RoutableUnit.class);
        RoutableUnit depot2 = mock(RoutableUnit.class);
        RoutableUnit depot3 = mock(RoutableUnit.class);

        when(depot1.getId()).thenReturn(d1);
        when(depot2.getId()).thenReturn(d2);
        when(depot3.getId()).thenReturn(d3);

        when(depot1.getLat()).thenReturn(BigDecimal.valueOf(40.0));
        when(depot2.getLat()).thenReturn(BigDecimal.valueOf(41.0));
        when(depot3.getLat()).thenReturn(BigDecimal.valueOf(42.0));

        when(depot1.getLgn()).thenReturn(BigDecimal.valueOf(-3.0));
        when(depot2.getLgn()).thenReturn(BigDecimal.valueOf(-4.0));
        when(depot3.getLgn()).thenReturn(BigDecimal.valueOf(-5.0));

        VehicleDto vehicle1 = mock(VehicleDto.class);
        VehicleDto vehicle2 = mock(VehicleDto.class);

        when(vehicle1.getId()).thenReturn(UUID.randomUUID());
        when(vehicle2.getId()).thenReturn(UUID.randomUUID());

        when(vehicle1.getStartDepotId()).thenReturn(d1);
        when(vehicle2.getStartDepotId()).thenReturn(d3);

        RoutableOrder order1 = mock(RoutableOrder.class);
        RoutableOrder order2 = mock(RoutableOrder.class);

        when(order1.getId()).thenReturn(UUID.randomUUID());
        when(order2.getId()).thenReturn(UUID.randomUUID());

        when(order1.getLat()).thenReturn(BigDecimal.valueOf(40.1));
        when(order2.getLat()).thenReturn(BigDecimal.valueOf(41.1));

        when(order1.getLng()).thenReturn(BigDecimal.valueOf(-3.1));
        when(order2.getLng()).thenReturn(BigDecimal.valueOf(-4.1));

        when(vehicleRepository.findDTOsByCompanyId(companyId))
            .thenReturn(List.of(vehicle1, vehicle2));

        when(unitRepository.findRotubleUnitsByCompanyId(companyId))
            .thenReturn(List.of(depot1, depot2, depot3));

        when(orderRepository.searchRoutableOrders(
            eq(companyId),
            anyBoolean(),
            anyBoolean(),
            any(Instant.class),
            any(Instant.class),
            anySet()
        )).thenReturn(List.of(order1, order2));

        // ACT: ONLY DEPOTS WITH VEHICLES

        contextAll.setShowAllDepots(false);

        RoutingContext filtered =
            provider.getNotClusteredContext(contextAll);

        // ASSERT

        assertThat(filtered.getDepots())
            .extracting(DepotDto::id)
            .containsExactly(d1.toString(), d3.toString());

        assertThat(filtered.getCustomers())
            .hasSize(2);

        assertThat(filtered.getVehicles())
            .hasSize(2);

        assertThat(filtered.getDepots())
            .extracting(DepotDto::matrixIndex)
            .containsExactly(0, 1);

        assertThat(filtered.getCustomers())
            .extracting(CustomerDto::matrixIndex)
            .containsExactly(2, 3);

        // ACT: ALL DEPOTS

        RoutingContext allContext = RoutingContext.builder()
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.ALL)
            .companyId(companyId)
            .showAllDepots(true)
            .build();

        RoutingContext all =
            provider.getNotClusteredContext(allContext);

        // ASSERT

        assertThat(all.getDepots())
            .extracting(DepotDto::id)
            .containsExactly(
                d1.toString(),
                d2.toString(),
                d3.toString()
            );

        assertThat(all.getDepots())
            .extracting(DepotDto::matrixIndex)
            .containsExactly(0, 1, 2);

        assertThat(all.getCustomers())
            .extracting(CustomerDto::matrixIndex)
            .containsExactly(3, 4);

        assertThat(all.getVehicles())
            .hasSize(2);
    }

    // ================= HELPERS =================

    private void mockEmptyAllData() {

        when(vehicleRepository.findDTOsByCompanyId(companyId))
            .thenReturn(List.of());

        when(unitRepository.findRotubleUnitsByCompanyId(companyId))
            .thenReturn(List.of());

        when(orderRepository.searchRoutableOrders(
            eq(companyId),
            anyBoolean(),
            anyBoolean(),
            any(Instant.class),
            any(Instant.class),
            anySet()
        )).thenReturn(List.of());
    }

    @Test
    void getClusteredContext_shouldLoadSelectedData() {

        // ARRANGE

        UUID selectedDepotId = UUID.randomUUID();
        UUID selectedCustomer1 = UUID.randomUUID();
        UUID selectedCustomer2 = UUID.randomUUID();

        Set<UUID> selectedDepots = Set.of(selectedDepotId);

        Set<UUID> selectedCustomers = Set.of(
            selectedCustomer1,
            selectedCustomer2
        );

        RoutableUnit depot = mock(RoutableUnit.class);

        when(depot.getId()).thenReturn(selectedDepotId);
        when(depot.getLat()).thenReturn(BigDecimal.valueOf(40.0));
        when(depot.getLgn()).thenReturn(BigDecimal.valueOf(-3.0));

        VehicleDto vehicle = mock(VehicleDto.class);

        when(vehicle.getId()).thenReturn(UUID.randomUUID());
        when(vehicle.getStartDepotId()).thenReturn(selectedDepotId);

        RoutableOrder order1 = mock(RoutableOrder.class);
        RoutableOrder order2 = mock(RoutableOrder.class);

        when(order1.getId()).thenReturn(selectedCustomer1);
        when(order2.getId()).thenReturn(selectedCustomer2);

        when(order1.getLat()).thenReturn(BigDecimal.valueOf(40.1));
        when(order2.getLat()).thenReturn(BigDecimal.valueOf(40.2));

        when(order1.getLng()).thenReturn(BigDecimal.valueOf(-3.1));
        when(order2.getLng()).thenReturn(BigDecimal.valueOf(-3.2));

        when(vehicleRepository.retrieveDTOsByCompanyIdInSelectedDepots(
            companyId,
            selectedDepots
        )).thenReturn(List.of(vehicle));

        when(unitRepository.retrieveDepotsByCompanyId(
            companyId,
            selectedDepots
        )).thenReturn(List.of(depot));

        when(orderRepository.retrieveSelectedClientsByCompanyIdAndStatus(
            eq(companyId),
            eq(Set.of(OrderStatus.PENDING, OrderStatus.IN_TRANSIT)),
            eq(selectedCustomers)
        )).thenReturn(List.of(order1, order2));

        RoutingContext context = RoutingContext.builder()
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.SUBSET)
            .companyId(companyId)
            .depotIds(selectedDepots)
            .customerIds(selectedCustomers)
            .build();

        // ACT

        RoutingContext result =
            provider.getClusteredContext(context);

        // ASSERT: DEPOTS

        assertThat(result.getDepots())
            .extracting(DepotDto::id)
            .containsExactly(selectedDepotId.toString());

        // ASSERT: CUSTOMERS

        assertThat(result.getCustomers())
            .extracting(CustomerDto::id)
            .containsExactly(
                selectedCustomer1.toString(),
                selectedCustomer2.toString()
            );

        // ASSERT: VEHICLES

        assertThat(result.getVehicles())
            .hasSize(1);

        assertThat(result.getVehicles().get(0).getStartDepotId())
            .isEqualTo(selectedDepotId.toString());

        // ASSERT: MATRIX INDEX

        assertThat(result.getDepots())
            .extracting(DepotDto::matrixIndex)
            .containsExactly(0);

        assertThat(result.getCustomers())
            .extracting(CustomerDto::matrixIndex)
            .containsExactly(1, 2);

        // VERIFY

        verify(vehicleRepository)
            .retrieveDTOsByCompanyIdInSelectedDepots(
                companyId,
                selectedDepots
            );

        verify(unitRepository)
            .retrieveDepotsByCompanyId(
                companyId,
                selectedDepots
            );

        verify(orderRepository)
            .retrieveSelectedClientsByCompanyIdAndStatus(
                companyId,
                Set.of(OrderStatus.PENDING, OrderStatus.IN_TRANSIT),
                selectedCustomers
            );
    }

    private void mockEmptySubsetData() {

        when(vehicleRepository.retrieveDTOsByCompanyIdInSelectedDepots(
            eq(companyId),
            anySet()
        )).thenReturn(List.of());

        when(unitRepository.retrieveDepotsByCompanyId(
            eq(companyId),
            anySet()
        )).thenReturn(List.of());

        when(orderRepository.retrieveSelectedClientsByCompanyIdAndStatus(
            eq(companyId),
            anySet(),
            anySet()
        )).thenReturn(List.of());
    }
}