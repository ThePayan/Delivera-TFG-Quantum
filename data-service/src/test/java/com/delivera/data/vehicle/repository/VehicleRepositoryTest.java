package com.delivera.data.vehicle.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;

import com.delivera.data.depot.model.OperationalUnit;
import com.delivera.data.depot.model.UnitType;
import com.delivera.data.fms.dto.solver.data.VehicleDto;
import com.delivera.data.vehicle.model.Vehicle;

// Ejecuta las consultas de verdad: un error en el texto de una @Query no se ve con el repositorio simulado
@DataJpaTest(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ContextConfiguration(classes = VehicleRepositoryTest.JpaConfig.class)
class VehicleRepositoryTest {

    @Configuration
    @EnableAutoConfiguration
    @EntityScan("com.delivera.data")
    @EnableJpaRepositories(basePackageClasses = VehicleRepository.class)
    static class JpaConfig {
    }

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private TestEntityManager entityManager;

    private final UUID companyId = UUID.randomUUID();
    private OperationalUnit selectedDepot;
    private Vehicle selectedVehicle;
    private Vehicle otherDepotVehicle;

    @BeforeEach
    void setUp() {
        selectedDepot = depot(companyId);
        selectedVehicle = vehicle(companyId, selectedDepot, "1111AAA", 100);
        otherDepotVehicle = vehicle(companyId, depot(companyId), "2222BBB", 50);

        UUID otherCompany = UUID.randomUUID();
        vehicle(otherCompany, depot(otherCompany), "3333CCC", 70);
        entityManager.flush();
    }

    @Test
    void retrievesOnlyTheVehiclesOfTheSelectedDepots() {
        List<VehicleDto> vehicles = vehicleRepository.retrieveDTOsByCompanyIdInSelectedDepots(
            companyId, Set.of(selectedDepot.getId()));

        assertThat(vehicles).singleElement().satisfies(vehicle -> {
            assertThat(vehicle.getId()).isEqualTo(selectedVehicle.getId());
            assertThat(vehicle.getCapacity()).isEqualTo(100);
            assertThat(vehicle.getStartDepotId()).isEqualTo(selectedDepot.getId());
        });
    }

    @Test
    void findsEveryVehicleOfTheCompany() {
        assertThat(vehicleRepository.findDTOsByCompanyId(companyId))
            .extracting(VehicleDto::getId)
            .containsExactlyInAnyOrder(selectedVehicle.getId(), otherDepotVehicle.getId());
    }

    private OperationalUnit depot(UUID company) {
        OperationalUnit unit = new OperationalUnit();
        unit.setCompanyId(company);
        unit.setOrgId(UUID.randomUUID());
        unit.setName("Depot");
        unit.setType(UnitType.values()[0]);
        return entityManager.persist(unit);
    }

    private Vehicle vehicle(UUID company, OperationalUnit depot, String plate, int capacity) {
        Vehicle vehicle = new Vehicle();
        vehicle.setCompanyId(company);
        vehicle.setDepot(depot);
        vehicle.setPlate(plate);
        vehicle.setCapacity(capacity);
        return entityManager.persist(vehicle);
    }
}
