package com.revocart.orderfulfillment.fulfillment;
import com.revocart.orderfulfillment.config.CarrierProperties;
import com.revocart.orderfulfillment.entity.Shipment;
import org.springframework.stereotype.Component;

@Component
public class ContractCarrierShipmentAdapter implements CarrierShipmentAdapter {
    private final CarrierProperties properties;
    public ContractCarrierShipmentAdapter(CarrierProperties properties){this.properties=properties;}
    @Override public void requestShipment(Shipment shipment) {
        if (properties.getAdapterBaseUrl()==null || properties.getAdapterBaseUrl().isBlank()) {
            throw new IllegalStateException("Carrier adapter base URL is not configured");
        }
        // External provider contract intentionally not fabricated; integration implementation is configuration-specific.
    }
}
