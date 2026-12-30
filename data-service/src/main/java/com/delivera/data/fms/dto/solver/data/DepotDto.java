package com.delivera.data.fms.dto.solver.data;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Datos de un deposito (punto de origen de vehiculos)")
public record DepotDto(
        @Schema(description = "Identificador unico del deposito", example = "DEP-1")
        String id,

        @Schema(description = "Latitud de la ubicacion del deposito", example = "40.4168")
        Double lat,

        @Schema(description = "Longitud de la ubicacion del deposito", example = "-3.7038")
        Double lng,

        @Schema(description = "Indice del deposito en la matriz de distancias", example = "0")
        Integer matrixIndex,

        @Schema(description = "Duracion maxima de una ruta que sale del deposito, en las unidades "
                + "de la matriz de distancias. Ausente o 0 es sin limite", example = "200")
        Double maxDuration
)implements Coordinates{

        /** Deposito sin limite de duracion, como los de las empresas. */
        public DepotDto(String id, Double lat, Double lng, Integer matrixIndex) {
                this(id, lat, lng, matrixIndex, null);
        }

        @Override
        public Double getLat() {
                return this.lat();
        }

        @Override
        public Double getLng() {
                return this.lng();
        }
}
