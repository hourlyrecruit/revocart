package com.revocart.orderfulfillment.service;

import com.revocart.orderfulfillment.config.OrderPolicyProperties;
import com.revocart.orderfulfillment.domain.*;
import com.revocart.orderfulfillment.dto.request.*;
import com.revocart.orderfulfillment.dto.response.*;
import com.revocart.orderfulfillment.entity.*;
import com.revocart.orderfulfillment.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class OrderFulfillmentService {
    private final OrderRepository orders;
    private final OrderStatusHistoryRepository history;
    private final OrderReturnRepository returns;
    private final ShipmentRepository shipments;
    private final ShipmentTrackingEventRepository trackingEvents;
    private final OutboxEventRepository outbox;
    private final IdempotencyRecordRepository idempotency;
    private final ProcessedEventRepository processed;
    private final OrderPolicyProperties policy;
    private final ObjectMapper mapper;

    public OrderFulfillmentService(OrderRepository orders, OrderStatusHistoryRepository history,
       OrderReturnRepository returns, ShipmentRepository shipments, ShipmentTrackingEventRepository trackingEvents,
       OutboxEventRepository outbox, IdempotencyRecordRepository idempotency, ProcessedEventRepository processed,
       OrderPolicyProperties policy, ObjectMapper mapper) {
        this.orders=orders; this.history=history; this.returns=returns; this.shipments=shipments;
        this.trackingEvents=trackingEvents; this.outbox=outbox; this.idempotency=idempotency;
        this.processed=processed; this.policy=policy; this.mapper=mapper;
    }

    @Transactional
    public OrderDetailResponse createInternal(CreateOrderRequest request, String idempotencyKey) {
        if (request == null) throw badRequest("Request is required");
        if (idempotencyKey == null || idempotencyKey.isBlank()) throw badRequest("Idempotency-Key is required");
        var existing = idempotency.findByScopeAndKey("ORDER_CREATE", idempotencyKey);
        if (existing.isPresent()) {
            if (existing.get().getResourceId() != null) return getDetailInternal(existing.get().getResourceId());
            throw conflict("Idempotency key has already been used");
        }
        var duplicateCheckout = orders.findByCheckoutId(request.checkoutId());
        if (duplicateCheckout.isPresent()) return toDetail(duplicateCheckout.get());

        validateTotals(request);
        UUID id=UUID.randomUUID();
        Order order=new Order();
        order.setId(id); order.setOrderNumber("ORD-"+System.currentTimeMillis()+"-"+id.toString().substring(0,8).toUpperCase());
        order.setBuyerId(request.buyerId()); order.setCheckoutId(request.checkoutId());
        order.setInventoryReservationId(request.inventoryReservationId()); order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setPaymentStatusRef("PENDING"); order.setSubtotal(request.subtotal().setScale(2));
        order.setDiscountTotal(request.discountTotal().setScale(2)); order.setTaxTotal(request.taxTotal().setScale(2));
        order.setShippingFee(request.shippingFee().setScale(2)); order.setGrandTotal(request.grandTotal().setScale(2));
        order.setCurrency(request.currency().toUpperCase());
        try { order.setShippingAddressSnapshot(mapper.writeValueAsString(request.shippingAddress())); }
        catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid shipping address"); }
        for (OrderItemRequest itemRequest: request.items()) {
            if (itemRequest.unitPrice().scale()>2) throw badRequest("Unit prices must use at most two decimal places");
            OrderItem item=new OrderItem();
            item.setId(UUID.randomUUID()); item.setProductId(itemRequest.productId()); item.setSku(itemRequest.sku());
            item.setTitleSnapshot(itemRequest.titleSnapshot()); item.setProductType(itemRequest.productType());
            item.setRefurbishmentGrade(itemRequest.refurbishmentGrade()); item.setQuantity(itemRequest.quantity());
            item.setUnitPrice(itemRequest.unitPrice().setScale(2));
            item.setDiscountAmount(itemRequest.discountAmount().setScale(2));
            item.setLineTotal(itemRequest.lineTotal().setScale(2));
            order.addItem(item);
        }
        orders.save(order);
        addHistory(order, null, OrderStatus.PENDING_PAYMENT, "INTERNAL", "M05/CHECKOUT", "Order placed");
        addOutbox(order.getId(), "Order", "OrderPlaced", "revocart.orders.placed.v1",
            "{\"orderId\":\""+order.getId()+"\",\"buyerId\":\""+order.getBuyerId()+"\",\"event\":\"OrderPlaced\"}");

        IdempotencyRecord record=new IdempotencyRecord(); record.setId(UUID.randomUUID());
        record.setScope("ORDER_CREATE"); record.setKey(idempotencyKey); record.setResourceId(id);
        idempotency.save(record);
        return toDetail(order);
    }

    private void validateTotals(CreateOrderRequest r) {
        BigDecimal itemSum=r.items().stream().map(i -> i.unitPrice().multiply(BigDecimal.valueOf(i.quantity())))
            .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        if (r.subtotal().setScale(2).compareTo(itemSum)!=0) throw badRequest("Subtotal does not match item totals");
        BigDecimal itemDiscounts=r.items().stream().map(OrderItemRequest::discountAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        if(r.discountTotal().setScale(2).compareTo(itemDiscounts)!=0)
            throw badRequest("Discount total does not match item discounts");
        for(OrderItemRequest item:r.items()){
            BigDecimal gross=item.unitPrice().multiply(BigDecimal.valueOf(item.quantity())).setScale(2);
            if(item.discountAmount().compareTo(gross)>0||
                gross.subtract(item.discountAmount()).compareTo(item.lineTotal().setScale(2))!=0)
                throw badRequest("Order item line total is inconsistent");
        }
        BigDecimal calculated=r.subtotal().subtract(r.discountTotal()).add(r.taxTotal()).add(r.shippingFee()).setScale(2);
        if (calculated.compareTo(r.grandTotal().setScale(2))!=0) throw badRequest("Grand total is inconsistent");
    }

    @Transactional(readOnly=true)
    public Page<OrderSummaryResponse> list(UUID buyerId, boolean staff, OrderStatus status, Pageable pageable) {
        Page<Order> page;
        if (staff) page=status==null?orders.findAll(pageable):orders.findByStatus(status,pageable);
        else page=status==null?orders.findByBuyerId(buyerId,pageable):orders.findByBuyerIdAndStatus(buyerId,status,pageable);
        return page.map(o -> new OrderSummaryResponse(o.getId(),o.getOrderNumber(),o.getStatus().name(),
            o.getPaymentStatusRef(),o.getGrandTotal(),o.getCurrency(),o.getCreatedAt()));
    }

    @Transactional(readOnly=true)
    public OrderDetailResponse getDetail(UUID orderId, UUID buyerId, boolean canRead) {
        Order order=orders.findById(orderId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found"));
        if (!canRead && (buyerId==null || !order.getBuyerId().equals(buyerId))) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Not permitted");
        return toDetail(order);
    }
    @Transactional(readOnly=true)
    public OrderDetailResponse getDetailInternal(UUID id) { return toDetail(orders.findById(id).orElseThrow(() -> notFound("Order not found"))); }

    @Transactional
    public OrderDetailResponse cancel(UUID orderId, UUID buyerId, boolean staff, String actorId,
                                      String actorType, String reason, String idempotencyKey) {
        if (idempotencyKey!=null) {
            var existing=idempotency.findByScopeAndKey("CANCEL:"+orderId,idempotencyKey);
            if (existing.isPresent()) return getDetailInternal(orderId);
        }
        Order order=orders.findById(orderId).orElseThrow(() -> notFound("Order not found"));
        if (!staff && !order.getBuyerId().equals(buyerId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Not permitted");
        if (!policy.getCancellationCutoffStatuses().contains(order.getStatus().name()))
            throw conflict("Cancellation is not allowed in status "+order.getStatus());
        OrderStatus from=order.getStatus(); order.setStatus(OrderStatus.CANCELLED);
        order.setRefundStatus("REFUND_REQUESTED"); orders.save(order);
        addHistory(order,from,OrderStatus.CANCELLED,actorType,actorId,reason);
        addOutbox(order.getId(),"Order","OrderCancelled","revocart.orders.lifecycle.v1",
            "{\"orderId\":\""+order.getId()+"\",\"event\":\"OrderCancelled\"}");
        shipments.findByOrderId(orderId).stream().filter(s->s.getStatus()!=ShipmentStatus.DELIVERED)
            .forEach(s->{s.setStatus(ShipmentStatus.CANCELLED);shipments.save(s);});
        if (idempotencyKey!=null) {
            IdempotencyRecord r=new IdempotencyRecord();r.setId(UUID.randomUUID());r.setScope("CANCEL:"+orderId);
            r.setKey(idempotencyKey);r.setResourceId(orderId);idempotency.save(r);
        }
        return toDetail(order);
    }

    @Transactional
    public OrderReturn createReturn(UUID orderId, UUID buyerId, CreateReturnRequest request, String idempotencyKey) {
        if (idempotencyKey==null||idempotencyKey.isBlank()) throw badRequest("Idempotency-Key is required");
        var existing=returns.findByOrderIdAndIdempotencyKey(orderId,idempotencyKey);
        if(existing.isPresent()) return existing.get();
        Order order=orders.findById(orderId).orElseThrow(() -> notFound("Order not found"));
        if(!order.getBuyerId().equals(buyerId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Not permitted");
        if(order.getStatus()!=OrderStatus.DELIVERED) throw conflict("Only delivered orders can be returned");
        var delivered=history.findByOrderIdOrderByCreatedAtAsc(orderId).stream()
            .filter(h->h.getToStatus()==OrderStatus.DELIVERED).map(OrderStatusHistory::getCreatedAt).findFirst();
        if(delivered.isPresent() && delivered.get().plusSeconds(policy.getReturnWindowDays()*86400L).isBefore(Instant.now()))
            throw conflict("Return window has expired");
        Map<UUID,Integer> available=new HashMap<>();
        for(OrderItem i:order.getItems())available.put(i.getId(),i.getQuantity());
        for(OrderReturn prior:returns.findByOrderId(orderId)){
            if(prior.getStatus()==ReturnStatus.REJECTED)continue;
            for(OrderReturnItem priorItem:prior.getItems())
                available.computeIfPresent(priorItem.getOrderItemId(),
                    (itemId,quantity)->Math.max(0,quantity-priorItem.getQuantity()));
        }
        Map<UUID,Integer> requested=new HashMap<>();
        for(ReturnItemRequest rr:request.items())requested.merge(rr.orderItemId(),rr.quantity(),Integer::sum);
        for(var entry:requested.entrySet()){
            if(!available.containsKey(entry.getKey())||entry.getValue()>available.get(entry.getKey()))
                throw badRequest("Return quantity exceeds purchased quantity");
        }
        OrderReturn ret=new OrderReturn();ret.setId(UUID.randomUUID());ret.setOrderId(orderId);
        ret.setType(request.type());ret.setReason(request.reason());ret.setStatus(ReturnStatus.REQUESTED);
        ret.setRequestedBy(buyerId);ret.setRequestedAt(Instant.now());ret.setIdempotencyKey(idempotencyKey);
        for(var requestedItem:requested.entrySet()){
            OrderReturnItem ri=new OrderReturnItem();ri.setId(UUID.randomUUID());
            ri.setOrderItemId(requestedItem.getKey());ri.setQuantity(requestedItem.getValue());ret.addItem(ri);
        }
        returns.save(ret);order.setStatus(OrderStatus.RETURN_REQUESTED);orders.save(order);
        addHistory(order,OrderStatus.DELIVERED,OrderStatus.RETURN_REQUESTED,"BUYER",buyerId.toString(),"Return requested");
        addOutbox(order.getId(),"Order","ReturnRequested","revocart.orders.lifecycle.v1",
            "{\"orderId\":\""+order.getId()+"\",\"returnId\":\""+ret.getId()+"\",\"event\":\"ReturnRequested\"}");
        return ret;
    }

    @Transactional
    public OrderReturn decideReturn(UUID orderId, UUID returnId, UUID actorId, ReturnDecisionRequest request) {
        Order order=orders.findById(orderId).orElseThrow(() -> notFound("Order not found"));
        OrderReturn ret=returns.findById(returnId).orElseThrow(() -> notFound("Return not found"));
        if(!ret.getOrderId().equals(orderId)||ret.getStatus()!=ReturnStatus.REQUESTED) throw conflict("Return is not in a decision state");
        boolean approve="APPROVE".equalsIgnoreCase(request.decision());
        ret.setStatus(approve?ReturnStatus.APPROVED:ReturnStatus.REJECTED);
        ret.setDecidedBy(actorId);ret.setDecidedAt(Instant.now());ret.setDecisionReason(request.reason());
        if(approve){
            ret.setRefundStatus("REFUND_REQUESTED");order.setStatus(OrderStatus.RETURN_APPROVED);
            addHistory(order,OrderStatus.RETURN_REQUESTED,OrderStatus.RETURN_APPROVED,"STAFF",actorId.toString(),request.reason());
            Shipment reverse=new Shipment();reverse.setId(UUID.randomUUID());reverse.setOrderId(orderId);reverse.setReturnId(returnId);
            reverse.setDirection("REVERSE_PICKUP");reverse.setStatus(ShipmentStatus.CREATED);
            shipments.save(reverse);
            addOutbox(order.getId(),"Order","ReturnApproved","revocart.orders.lifecycle.v1",
                "{\"orderId\":\""+order.getId()+"\",\"returnId\":\""+returnId+"\",\"event\":\"ReturnApproved\"}");
        }else{
            order.setStatus(OrderStatus.DELIVERED);
            addHistory(order,OrderStatus.RETURN_REQUESTED,OrderStatus.DELIVERED,"STAFF",actorId.toString(),request.reason());
        }
        returns.save(ret);orders.save(order);return ret;
    }

    @Transactional
    public void paymentCaptured(String eventId, UUID orderId) {
        if(!claimEvent(eventId,"PaymentCaptured"))return;
        Order order=orders.findById(orderId).orElseThrow(() -> notFound("Order not found"));
        if(order.getStatus()==OrderStatus.PENDING_PAYMENT){
            order.setStatus(OrderStatus.CONFIRMED);order.setPaymentStatusRef("CAPTURED");orders.save(order);
            addHistory(order,OrderStatus.PENDING_PAYMENT,OrderStatus.CONFIRMED,"SYSTEM","M07","Payment captured");
            if(shipments.findByOrderId(orderId).isEmpty()){
                Shipment s=new Shipment();s.setId(UUID.randomUUID());s.setOrderId(orderId);s.setDirection("OUTBOUND");
                s.setStatus(ShipmentStatus.CREATED);shipments.save(s);
                addOutbox(s.getId(),"Shipment","ShipmentCreated","revocart.fulfillment.shipment.v1",
                    "{\"shipmentId\":\""+s.getId()+"\",\"orderId\":\""+orderId+"\",\"event\":\"ShipmentCreated\"}");
            }
            order.setStatus(OrderStatus.PROCESSING_FULFILLMENT);orders.save(order);
            addHistory(order,OrderStatus.CONFIRMED,OrderStatus.PROCESSING_FULFILLMENT,"SYSTEM","M06","Shipment requested");
            addOutbox(order.getId(),"Order","OrderConfirmed","revocart.orders.lifecycle.v1",
                "{\"orderId\":\""+order.getId()+"\",\"event\":\"OrderConfirmed\"}");
        }
    }

    @Transactional
    public void paymentFailed(String eventId, UUID orderId) {
        if(!claimEvent(eventId,"PaymentFailed"))return;
        Order order=orders.findById(orderId).orElseThrow(() -> notFound("Order not found"));
        if(order.getStatus()==OrderStatus.PENDING_PAYMENT){
            order.setStatus(OrderStatus.CANCELLED);order.setPaymentStatusRef("FAILED");orders.save(order);
            addHistory(order,OrderStatus.PENDING_PAYMENT,OrderStatus.CANCELLED,"SYSTEM","M07","Payment failed");
            addOutbox(order.getId(),"Order","OrderCancelled","revocart.orders.lifecycle.v1",
                "{\"orderId\":\""+order.getId()+"\",\"event\":\"OrderCancelled\"}");
        }
    }

    @Transactional
    public void refundCompleted(String eventId, UUID orderId) {
        if(!claimEvent(eventId,"RefundCompleted"))return;
        Order order=orders.findById(orderId).orElseThrow(() -> notFound("Order not found"));
        order.setRefundStatus("COMPLETED");orders.save(order);
        returns.findByOrderId(orderId).forEach(r->{if(r.getStatus()==ReturnStatus.APPROVED){r.setRefundStatus("COMPLETED");r.setStatus(ReturnStatus.COMPLETED);returns.save(r);}});
    }

    private boolean claimEvent(String eventId,String type){
        if(eventId==null||eventId.isBlank())throw badRequest("eventId is required");
        if(processed.existsById(eventId))return false;
        ProcessedEvent p=new ProcessedEvent();p.setEventId(eventId);p.setEventType(type);p.setProcessedAt(Instant.now());processed.save(p);return true;
    }

    private void addHistory(Order order,OrderStatus from,OrderStatus to,String actorType,String actorId,String reason){
        OrderStatusHistory h=new OrderStatusHistory();h.setId(UUID.randomUUID());h.setOrderId(order.getId());
        h.setFromStatus(from);h.setToStatus(to);h.setActorType(actorType);h.setActorId(actorId);h.setReason(reason);h.setCreatedAt(Instant.now());history.save(h);
    }
    private void addOutbox(UUID id,String aggregateType,String eventType,String topic,String payload){
        OutboxEvent e=new OutboxEvent();e.setId(UUID.randomUUID());e.setAggregateId(id);e.setAggregateType(aggregateType);
        e.setEventType(eventType);e.setTopic(topic);e.setPayload(payload);e.setStatus("PENDING");outbox.save(e);
    }

    private OrderDetailResponse toDetail(Order o){
        Object address=null; try{address=mapper.readValue(o.getShippingAddressSnapshot(), Object.class);}catch(Exception e){address=o.getShippingAddressSnapshot();}
        List<OrderItemResponse> items=o.getItems().stream().map(i->new OrderItemResponse(i.getId(),i.getProductId(),i.getSku(),
            i.getTitleSnapshot(),i.getProductType(),i.getRefurbishmentGrade(),i.getQuantity(),i.getUnitPrice(),
            i.getDiscountAmount(),i.getLineTotal())).toList();
        List<OrderStatusHistoryResponse> hs=history.findByOrderIdOrderByCreatedAtAsc(o.getId()).stream().map(h->new OrderStatusHistoryResponse(
            h.getFromStatus()==null?null:h.getFromStatus().name(),h.getToStatus().name(),h.getActorId(),h.getActorType(),h.getReason(),h.getCreatedAt())).toList();
        List<ShipmentResponse> ss=shipments.findByOrderId(o.getId()).stream().map(this::toShipment).toList();
        List<OrderReturnResponse> rs=returns.findByOrderId(o.getId()).stream().map(r->new OrderReturnResponse(r.getId(),r.getType(),r.getReason(),
            r.getStatus().name(),r.getReplacementOrderId(),r.getRefundStatus(),r.getRequestedAt(),r.getDecidedAt(),
            r.getItems().stream().map(i->new ReturnItemResponse(i.getOrderItemId(),i.getQuantity())).toList())).toList();
        return new OrderDetailResponse(o.getId(),o.getOrderNumber(),o.getBuyerId(),o.getCheckoutId(),o.getStatus().name(),
            o.getPaymentStatusRef(),o.getSubtotal(),o.getDiscountTotal(),o.getTaxTotal(),o.getShippingFee(),o.getGrandTotal(),
            o.getCurrency(),address,o.getCreatedAt(),o.getUpdatedAt(),items,hs,ss,rs);
    }
    private ShipmentResponse toShipment(Shipment s){
        List<ShipmentTrackingResponse> ts=s.getEvents().stream().map(e->new ShipmentTrackingResponse(e.getCarrierEventId(),
            e.getCarrierStatus(),e.getMappedStatus()==null?null:e.getMappedStatus().name(),e.getLocation(),e.getOccurredAt(),e.getReceivedAt())).toList();
        return new ShipmentResponse(s.getId(),s.getOrderId(),s.getReturnId(),s.getDirection(),s.getCarrierCode(),s.getTrackingNumber(),
            s.getAwbRef(),s.getLabelS3Key(),s.getStatus().name(),s.getCreatedAt(),s.getUpdatedAt(),ts);
    }
    public ShipmentResponse shipmentDetail(Shipment s){return toShipment(s);}
    public List<ShipmentResponse> shipments(UUID orderId){return shipments.findByOrderId(orderId).stream().map(this::toShipment).toList();}
    public OrderReturnResponse toReturn(OrderReturn r){
        return new OrderReturnResponse(r.getId(),r.getType(),r.getReason(),r.getStatus().name(),
            r.getReplacementOrderId(),r.getRefundStatus(),r.getRequestedAt(),r.getDecidedAt(),
            r.getItems().stream().map(i->new ReturnItemResponse(i.getOrderItemId(),i.getQuantity())).toList());
    }
    public ResponseStatusException badRequest(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}
    public ResponseStatusException conflict(String m){return new ResponseStatusException(HttpStatus.CONFLICT,m);}
    public ResponseStatusException notFound(String m){return new ResponseStatusException(HttpStatus.NOT_FOUND,m);}
}
