package com.revocart.orderfulfillment.fulfillment;
import com.revocart.orderfulfillment.entity.Shipment;
public interface CarrierShipmentAdapter {
    void requestShipment(Shipment shipment) throws Exception;
}
