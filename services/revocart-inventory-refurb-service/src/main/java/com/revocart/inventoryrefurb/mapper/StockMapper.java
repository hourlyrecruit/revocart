package com.revocart.inventoryrefurb.mapper;

import com.revocart.inventoryrefurb.dto.response.ProductConfigResponse;
import com.revocart.inventoryrefurb.dto.response.QuantityReceiptResponse;
import com.revocart.inventoryrefurb.dto.response.StockItemResponse;
import com.revocart.inventoryrefurb.dto.response.StockTransferResponse;
import com.revocart.inventoryrefurb.entity.InventoryProductConfig;
import com.revocart.inventoryrefurb.entity.InventoryStockItem;
import com.revocart.inventoryrefurb.entity.InventoryStockTransfer;
import com.revocart.inventoryrefurb.entity.Warehouse;
import org.springframework.stereotype.Component;

@Component
public class StockMapper {

    public StockItemResponse toStockItemResponse(InventoryStockItem item, Warehouse warehouse,
                                                 InventoryProductConfig config) {
        int onHand = item.getOnHandQuantity();
        int reserved = item.getReservedQuantity();
        int effectiveThreshold = item.getLowStockThreshold() != 0
                ? item.getLowStockThreshold()
                : (config == null ? 0 : config.getLowStockThreshold());
        return new StockItemResponse(
                item.getId(),
                item.getCatalogProductId(),
                item.getVariantKey(),
                item.getWarehouseId(),
                warehouse == null ? null : warehouse.getCode(),
                item.getSku(),
                onHand,
                reserved,
                onHand - reserved,
                item.getLowStockThreshold(),
                effectiveThreshold,
                item.getLastUnitCost(),
                item.getCurrency(),
                item.getUpdatedAt()
        );
    }

    public ProductConfigResponse toProductConfigResponse(InventoryProductConfig config) {
        return new ProductConfigResponse(
                config.getCatalogProductId(),
                config.getInventoryModel(),
                config.getLowStockThreshold(),
                config.getCreatedAt(),
                config.getUpdatedAt()
        );
    }

    public StockTransferResponse toTransferResponse(InventoryStockTransfer transfer) {
        return new StockTransferResponse(
                transfer.getId(),
                transfer.getTransferReference(),
                transfer.getCatalogProductId(),
                transfer.getVariantKey(),
                transfer.getFromWarehouseId(),
                transfer.getToWarehouseId(),
                transfer.getQuantity(),
                transfer.getCreatedAt()
        );
    }

    public QuantityReceiptResponse toQuantityReceiptResponse(InventoryStockItem item, java.util.UUID receiptId,
                                                             String receiptReference, int quantity,
                                                             java.time.Instant createdAt) {
        return new QuantityReceiptResponse(
                item.getId(),
                receiptId,
                receiptReference,
                item.getWarehouseId(),
                quantity,
                item.getOnHandQuantity(),
                createdAt
        );
    }
}
