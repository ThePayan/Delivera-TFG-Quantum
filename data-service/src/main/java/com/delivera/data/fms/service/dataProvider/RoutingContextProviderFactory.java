package com.delivera.data.fms.service.dataProvider;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.delivera.data.fms.dto.solver.context.RoutingSource;

@Component
public class RoutingContextProviderFactory {

    private final Map<RoutingSource, RoutingContextProvider> providers;

    public RoutingContextProviderFactory(List<RoutingContextProvider> providers) {

        this.providers = providers.stream()
            .collect(Collectors.toMap(
                RoutingContextProvider::source,
                Function.identity()
            ));
    }

    public RoutingContextProvider get(RoutingSource type) {

        RoutingContextProvider provider = providers.get(type);
    
        if (provider == null) {
            throw new IllegalArgumentException(
                "No RoutingSource registered for type: " + type
            );
        }
    
        return provider;
    }

    

}
