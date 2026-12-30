package com.delivera.data.fms.service.matrix;

import org.springframework.stereotype.Component;

import com.delivera.data.fms.dto.solver.data.Coordinates;
import com.delivera.data.fms.dto.solver.info.MatrixType;

@Component
public class HaversineDistanceMatrixStrategy extends BaseDistanceMatrixStrategy {

    public class Haversine {

        public static double  distanceKm(
            double lat1,
            double lon1,
            double lat2,
            double lon2
        ) {
            final double R = 6371.0; // radio Tierra km
    
            double dLat = Math.toRadians(lat2 - lat1);
            double dLon = Math.toRadians(lon2 - lon1);
    
            double a =
                Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2)
                * Math.sin(dLon / 2);
    
            double c = 2 * Math.atan2(
                Math.sqrt(a),
                Math.sqrt(1 - a)
            );
    
            return R * c;
        }
    }

    @Override
    protected double distance(Coordinates from, Coordinates to) {
        return Haversine.distanceKm(
            from.getLat(),
            from.getLng(),
            to.getLat(),
            to.getLng()
        );
    }

    @Override
    public MatrixType getType() {
        return MatrixType.HAVERSINE;
    }
}
