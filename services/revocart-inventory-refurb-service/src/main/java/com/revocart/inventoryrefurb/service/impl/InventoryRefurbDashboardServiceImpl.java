
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.response.InventoryRefurbDashboardResponse;
import com.revocart.inventoryrefurb.entity.InventoryBalance;
import com.revocart.inventoryrefurb.entity.InventoryUnit;
import com.revocart.inventoryrefurb.entity.RefurbishmentJob;
import com.revocart.inventoryrefurb.entity.StockUnitStatus;
import com.revocart.inventoryrefurb.entity.RefurbishmentStatus;
import com.revocart.inventoryrefurb.repository.InventoryBalanceRepository;
import com.revocart.inventoryrefurb.repository.InventoryUnitRepository;
import com.revocart.inventoryrefurb.repository.RefurbishmentJobRepository;
import com.revocart.inventoryrefurb.service.InventoryRefurbDashboardService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class InventoryRefurbDashboardServiceImpl
        implements InventoryRefurbDashboardService {

    private final InventoryBalanceRepository balanceRepository;
    private final InventoryUnitRepository unitRepository;
    private final RefurbishmentJobRepository jobRepository;

    public InventoryRefurbDashboardServiceImpl(
            InventoryBalanceRepository balanceRepository,
            InventoryUnitRepository unitRepository,
            RefurbishmentJobRepository jobRepository) {

        this.balanceRepository = balanceRepository;
        this.unitRepository = unitRepository;
        this.jobRepository = jobRepository;
    }

    @Override
    public InventoryRefurbDashboardResponse getDashboardSummary() {

        List<InventoryBalance> balances = balanceRepository.findAll();
        List<InventoryUnit> units = unitRepository.findAll();
        List<RefurbishmentJob> jobs = jobRepository.findAll();

        InventoryRefurbDashboardResponse response =
                new InventoryRefurbDashboardResponse();

        // Inventory balance statistics
        long totalStock = balances.stream()
                .mapToLong(InventoryBalance::getQuantityOnHand)
                .sum();

        long availableStock = balances.stream()
                .mapToLong(InventoryBalance::getAvailableQuantity)
                .sum();

        long reservedStock = balances.stream()
                .mapToLong(InventoryBalance::getQuantityReserved)
                .sum();

        response.setTotalInventoryBalances(balances.size());
        response.setTotalStockQuantity(totalStock);
        response.setAvailableStockQuantity(availableStock);
        response.setReservedStockQuantity(reservedStock);

        // Inventory unit statistics
        response.setTotalInventoryUnits(units.size());

        response.setAvailableUnits(
                countUnitsByStatus(units, StockUnitStatus.AVAILABLE));

        response.setReservedUnits(
                countUnitsByStatus(units, StockUnitStatus.RESERVED));

        response.setSoldUnits(
                countUnitsByStatus(units, StockUnitStatus.SOLD));

        response.setDamagedUnits(
                countUnitsByStatus(units, StockUnitStatus.DAMAGED));

        response.setUnitsUnderInspection(
                countUnitsByStatus(units, StockUnitStatus.UNDER_INSPECTION));

        response.setUnitsUnderRefurbishment(
                countUnitsByStatus(units, StockUnitStatus.UNDER_REFURBISHMENT));

        response.setQuarantinedUnits(
                countUnitsByStatus(units, StockUnitStatus.QUARANTINED));

        // Refurbishment job statistics
        response.setTotalRefurbishmentJobs(jobs.size());

        response.setPendingRefurbishmentJobs(
                countJobsByStatus(jobs, RefurbishmentStatus.PENDING));

        response.setInProgressRefurbishmentJobs(
                countJobsByStatus(jobs, RefurbishmentStatus.IN_PROGRESS));

        response.setCompletedRefurbishmentJobs(
                countJobsByStatus(jobs, RefurbishmentStatus.COMPLETED));

        response.setFailedRefurbishmentJobs(
                countJobsByStatus(jobs, RefurbishmentStatus.FAILED));

        response.setCancelledRefurbishmentJobs(
                countJobsByStatus(jobs, RefurbishmentStatus.CANCELLED));

        return response;
    }

    private long countUnitsByStatus(
            List<InventoryUnit> units,
            StockUnitStatus status) {

        return units.stream()
                .filter(unit -> unit.getStatus() == status)
                .count();
    }

    private long countJobsByStatus(
            List<RefurbishmentJob> jobs,
            RefurbishmentStatus status) {

        return jobs.stream()
                .filter(job -> job.getStatus() == status)
                .count();
    }
}
