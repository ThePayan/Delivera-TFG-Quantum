package com.delivera.data.fms.service.dataProvider;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.delivera.data.depot.repository.OperationalUnitRepository;
import com.delivera.data.fms.dto.solver.cluster.DeliveryWindow;
import com.delivera.data.fms.dto.solver.context.RoutingConstants;
import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.context.RoutingSource;
import com.delivera.data.fms.dto.solver.context.RoutingStage;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.data.VehicleProjection;
import com.delivera.data.fms.service.mapper.CustomerMapper;
import com.delivera.data.fms.service.mapper.DepotMapper;
import com.delivera.data.fms.service.mapper.VehicleMapper;
import com.delivera.data.order.model.OrderStatus;
import com.delivera.data.order.repository.OrderRepository;
import com.delivera.data.vehicle.repository.VehicleRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class CompanyRoutingContextProvider implements RoutingContextProvider {

    private final OperationalUnitRepository unitRepository;
    private final OrderRepository orderRepository;
    private final VehicleRepository vehicleRepository;

    private final VehicleMapper vehicleMapper;

    private final DepotMapper depotMapper;

    private final CustomerMapper customerMapper;

    @Override
    public RoutingSource source() {
        return RoutingSource.COMPANY;
    }

    @Override
    public RoutingContext enrich(RoutingContext context) {
        RoutingContext newContext = context;
        if (RoutingStage.ALL.equals(context.getStage())) {
            newContext = getNotClusteredContext(newContext);
        } else if (RoutingStage.SUBSET.equals(context.getStage())) {
            newContext = getClusteredContext(newContext);
        } else {
            throw new IllegalArgumentException(
                "No RoutingStage registered for type: " + context.getStage()
            );
        }

       return newContext;
    }


    public RoutingContext getNotClusteredContext(RoutingContext context) {
        UUID companyId = context.getCompanyId();
        boolean showAllDepots = context.isShowAllDepots();
        Instant minInstant = RoutingConstants.MIN_DATE;
        Instant maxInstant = RoutingConstants.MAX_DATE;
        DeliveryWindow window = context.getDeliveryWindow() != null
            ? context.getDeliveryWindow()
            : DeliveryWindow.allOrders();

        AtomicInteger index = new AtomicInteger(0); // Es literalmente un contador en este caso (sino habría que usar 2 bucles for para asignar el index a cada depot y customer)
        List<VehicleProjection> vehicleDtos = vehicleMapper.toProjection(
            vehicleRepository.findDTOsByCompanyId(companyId)
        );
       
      
        Set<String> depotsWithVehicle = vehicleDtos
        .stream().map(vehicle -> vehicle.getStartDepotId()).collect(Collectors.toSet());
    
        List<DepotDto> depotDtos = depotMapper.toDto( 
            unitRepository.findRotubleUnitsByCompanyId(companyId),
            depotsWithVehicle,
            showAllDepots,
            index
        );

        

        Instant fromDate = window.getFromDate() == null ? minInstant : window.getFromDate();
        Instant toDate = window.getToDate() == null ? maxInstant : window.getToDate();

        List<CustomerDto> customerDtos = customerMapper.toDto(
            orderRepository.searchRoutableOrders(
                companyId,
                window.isIncludeNullsFromDate(),
                window.isIncludeNullsToDate(),
                fromDate,
                toDate,
                Set.of(OrderStatus.PENDING, OrderStatus.IN_TRANSIT)
            ), 
            index
        );

        context.setVehicles(vehicleDtos);
        context.setDepots(depotDtos);
        context.setCustomers(customerDtos);


        return context;
    }

    public RoutingContext getClusteredContext(RoutingContext context) {
        UUID companyId = context.getCompanyId();
        Set<UUID> depots = context.getDepotIds();
        Set<UUID> clients = context.getCustomerIds(); 

        AtomicInteger index = new AtomicInteger(0); // Es literalmente un contador en este caso (sino habría que usar 2 bucles for para asignar el index a cada depot y customer)
        List<VehicleProjection> vehicleDtos = vehicleMapper.toProjection(
            vehicleRepository.retrieveDTOsByCompanyIdInSelectedDepots(
                companyId, depots
            )
        );
       
      
        Set<String> depotsWithVehicle = vehicleDtos
        .stream().map(vehicle -> vehicle.getStartDepotId()).collect(Collectors.toSet());
        
        
        List<DepotDto> depotDtos =  depotMapper.toDto(
            unitRepository.retrieveDepotsByCompanyId(companyId, depots),
            depotsWithVehicle,
            false,
            index
        );
        

        List<CustomerDto> customerDtos = customerMapper.toDto(
            orderRepository.retrieveSelectedClientsByCompanyIdAndStatus(
                companyId, 
                Set.of(OrderStatus.PENDING, OrderStatus.IN_TRANSIT),
                clients
            ),
            index
        );
        
        context.setVehicles(vehicleDtos);
        context.setDepots(depotDtos);
        context.setCustomers(customerDtos);


        return context;
    }

     @Override
    public void validate(RoutingContext context) throws IllegalArgumentException {
        List<String> errors = new ArrayList<>();
        String reference = "COMPANY CONTEXT PROVIDER";
        
        if (!source().equals(context.getSource())) {
            errors.add(
                reference+
                ": THE SOURCE DOESN'T MATCH WITH THE CONTEXT: "
                + context.getStage()
            );
        }

        if (context.getCompanyId() == null) {
            errors.add(reference+": A COMPANY ID IS REQUIRED");
        }

        if (context.getStage() == null) {
            errors.add(reference+": STAGE IS REQUIRED");
        }
        
        boolean subsetStage = RoutingStage.SUBSET.equals(context.getStage());
        boolean hasDepots = context.getDepotIds() != null;
        boolean hasCustomers = context.getCustomerIds() != null;

        if (subsetStage && !hasDepots) {
            errors.add(reference+": DEPOT IDS MUST NOT BE NULL");
        }

        if (subsetStage && !hasCustomers) {
            errors.add(reference+": CUSTOMER IDS MUST NOT BE NULL");
        }

        if (errors.isEmpty()) return;

        throw new IllegalArgumentException(String.join(", ", errors));
    }


    
    
}
