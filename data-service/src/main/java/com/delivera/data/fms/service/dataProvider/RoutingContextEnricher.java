package com.delivera.data.fms.service.dataProvider;

import org.springframework.stereotype.Component;

import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.context.RoutingSource;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RoutingContextEnricher {

    private final RoutingContextProviderFactory factory;

    public RoutingContext enrich(RoutingContext context) {
        RoutingSource source = context.getSource();

        var provider = factory.get(source);

        provider.validate(context);
        
        return provider.enrich(context);
    }

}
