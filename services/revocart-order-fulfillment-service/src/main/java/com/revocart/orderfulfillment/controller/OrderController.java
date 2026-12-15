package com.revocart.orderfulfillment.controller;

import com.revocart.orderfulfillment.domain.OrderStatus;
import com.revocart.orderfulfillment.dto.request.*;
import com.revocart.orderfulfillment.dto.response.*;
import com.revocart.orderfulfillment.security.AuthenticatedPrincipal;
import com.revocart.orderfulfillment.service.OrderFulfillmentService;
import com.revocart.orderfulfillment.entity.OrderReturn;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class OrderController {
    private final OrderFulfillmentService service;
    private final AuthenticatedPrincipal auth;
    public OrderController(OrderFulfillmentService service,AuthenticatedPrincipal auth){this.service=service;this.auth=auth;}

    @PostMapping("/internal/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDetailResponse create(@RequestHeader("Idempotency-Key") String key,@Valid @RequestBody CreateOrderRequest request){
        return service.createInternal(request,key);
    }
    @GetMapping("/orders")
    public Page<OrderSummaryResponse> list(Authentication authentication,
        @RequestParam(required=false) OrderStatus status, Pageable pageable){
        UUID buyer=auth.userId(authentication);
        boolean staff=auth.isStaff(authentication);
        if(buyer==null&&!staff)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Missing buyer subject");
        return service.list(buyer,staff,status,pageable);
    }
    @GetMapping("/orders/{orderId}")
    public OrderDetailResponse detail(@PathVariable UUID orderId,Authentication authentication){
        UUID buyer=auth.userId(authentication);
        boolean read=auth.hasPermission(authentication,"ORDER_READ")||auth.isStaff(authentication);
        return service.getDetail(orderId,buyer,read);
    }
    @PostMapping("/orders/{orderId}/cancel")
    public OrderDetailResponse cancel(@PathVariable UUID orderId,Authentication authentication,
        @RequestHeader(value="Idempotency-Key",required=false) String key,@Valid @RequestBody(required=false) CancelOrderRequest request){
        UUID actor=auth.userId(authentication);
        boolean staff=auth.isStaff(authentication)&&auth.hasPermission(authentication,"ORDER_CANCEL");
        if(!staff && actor==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Missing buyer subject");
        if(!staff&&key==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Idempotency-Key is required");
        return service.cancel(orderId,actor,staff,actor==null?null:actor.toString(),
            staff?"STAFF":"BUYER",request==null||request.reason()==null?"Cancelled":request.reason(),key);
    }
    @PostMapping("/orders/{orderId}/returns")
    public OrderReturnResponse createReturn(@PathVariable UUID orderId,Authentication authentication,
        @RequestHeader("Idempotency-Key") String key,@Valid @RequestBody CreateReturnRequest request){
        UUID buyer=auth.userId(authentication);
        if(buyer==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Missing buyer subject");
        return service.toReturn(service.createReturn(orderId,buyer,request,key));
    }
    @PostMapping("/admin/orders/{orderId}/returns/{returnId}/decision")
    public OrderReturnResponse decide(@PathVariable UUID orderId,@PathVariable UUID returnId,Authentication authentication,
        @Valid @RequestBody ReturnDecisionRequest request){
        if(!auth.hasPermission(authentication,"RETURN_APPROVE"))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"RETURN_APPROVE permission required");
        UUID actor=auth.userId(authentication);if(actor==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Missing staff subject");
        return service.toReturn(service.decideReturn(orderId,returnId,actor,request));
    }
    @GetMapping("/orders/{orderId}/shipments")
    public List<ShipmentResponse> shipments(@PathVariable UUID orderId,Authentication authentication){
        UUID buyer=auth.userId(authentication);
        boolean read=auth.isStaff(authentication)||auth.hasPermission(authentication,"ORDER_READ");
        OrderDetailResponse detail=service.getDetail(orderId,buyer,read);
        return detail.shipments();
    }
}
