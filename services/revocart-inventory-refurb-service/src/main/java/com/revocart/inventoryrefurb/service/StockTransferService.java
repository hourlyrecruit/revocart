package com.revocart.inventoryrefurb.service;

import com.revocart.inventoryrefurb.dto.request.StockTransferRequest;
import com.revocart.inventoryrefurb.dto.response.StockTransferResponse;

public interface StockTransferService {

    StockTransferResponse transferStock(StockTransferRequest request);

}