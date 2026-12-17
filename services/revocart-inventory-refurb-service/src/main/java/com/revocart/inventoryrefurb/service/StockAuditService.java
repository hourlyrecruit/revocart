
package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.response.StockAuditResponse;
import com.revocart.inventoryrefurb.entity.StockMovementType;

import java.util.List;

public interface StockAuditService {

    List<StockAuditResponse> getAllStockAudits();

    StockAuditResponse getStockAuditById(Long movementId);

    List<StockAuditResponse> getAuditHistoryByBalance(Long balanceId);

    List<StockAuditResponse> getAuditHistoryBySku(String sku);

    List<StockAuditResponse> getAuditHistoryByMovementType(
            StockMovementType movementType
    );

    List<StockAuditResponse> getAuditHistoryByReferenceId(
            String referenceId
    );
}
