package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Schema(description = "Supplier stock item.")
public record SupplierStockItem(
        @Schema(description = "Catalog product ID.") UUID catalogProductId,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Device category.") @NotBlank(message = "Device category is required") String deviceCategory,
        @Schema(description = "Brand.") @NotBlank(message = "Brand is required") String brand,
        @Schema(description = "Model.") @NotBlank(message = "Model is required") String model,
        @Schema(description = "Variant.") String variant,
        @Schema(description = "Storage capacity.") String storage,
        @Schema(description = "Purchase year.") Integer purchaseYear,
        @Schema(description = "Condition grade.") String conditionGrade,
        @Schema(description = "Quantity, 1 to 500.") @Min(value = 1, message = "Quantity must be between 1 and 500")
        @Max(value = 500, message = "Quantity must be between 1 and 500")
        Integer quantity,
        @Schema(description = "Unit cost.") BigDecimal unitCost,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Serial numbers.") List<String> serialNumbers,
        @Schema(description = "IMEI numbers.") List<String> imeiNumbers
) {
}
