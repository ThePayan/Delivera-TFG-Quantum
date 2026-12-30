package com.delivera.data.fms.service.mapper;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.order.dto.RoutableOrder;

@Component
public class CustomerMapper {

    public List<CustomerDto> toDto(
        List<RoutableOrder> orders,
        AtomicInteger index
    ) {

        return orders.stream()
            .map(order -> new CustomerDto(
                order.getId().toString(),
                1,
                order.getLat().doubleValue(),
                order.getLng().doubleValue(),
                index.getAndIncrement()
            ))
            .toList();
    }

}