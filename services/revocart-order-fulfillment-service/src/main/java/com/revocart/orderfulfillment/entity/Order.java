package com.revocart.orderfulfillment.entity;

import com.revocart.orderfulfillment.domain.OrderStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class Order {
    @Id private UUID id;
    @Column(name="order_number", nullable=false, unique=true) private String orderNumber;
    @Column(name="buyer_id", nullable=false) private UUID buyerId;
    @Column(name="checkout_id", nullable=false, unique=true) private UUID checkoutId;
    @Column(name="inventory_reservation_id") private UUID inventoryReservationId;
    @Enumerated(EnumType.STRING) @Column(name="order_status", nullable=false) private OrderStatus status;
    @Column(name="payment_status_ref") private String paymentStatusRef;
    @Column(precision=19, scale=2, nullable=false) private BigDecimal subtotal;
    @Column(name="discount_total", precision=19, scale=2, nullable=false) private BigDecimal discountTotal;
    @Column(name="tax_total", precision=19, scale=2, nullable=false) private BigDecimal taxTotal;
    @Column(name="shipping_fee", precision=19, scale=2, nullable=false) private BigDecimal shippingFee;
    @Column(name="grand_total", precision=19, scale=2, nullable=false) private BigDecimal grandTotal;
    @Column(nullable=false, length=3) private String currency;
    @Column(name="shipping_address_snapshot", nullable=false, columnDefinition="text") private String shippingAddressSnapshot;
    @Column(name="refund_status") private String refundStatus;
    @Version private long version;
    @Column(name="created_at", nullable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false) private Instant updatedAt;
    @OneToMany(mappedBy="order", cascade=CascadeType.ALL, orphanRemoval=true)
    private List<OrderItem> items = new ArrayList<>();

    @PrePersist void prePersist() { if (createdAt == null) createdAt=Instant.now(); updatedAt=Instant.now(); }
    @PreUpdate void preUpdate() { updatedAt=Instant.now(); }
    public UUID getId(){return id;} public void setId(UUID id){this.id=id;}
    public String getOrderNumber(){return orderNumber;} public void setOrderNumber(String v){orderNumber=v;}
    public UUID getBuyerId(){return buyerId;} public void setBuyerId(UUID v){buyerId=v;}
    public UUID getCheckoutId(){return checkoutId;} public void setCheckoutId(UUID v){checkoutId=v;}
    public UUID getInventoryReservationId(){return inventoryReservationId;} public void setInventoryReservationId(UUID v){inventoryReservationId=v;}
    public OrderStatus getStatus(){return status;} public void setStatus(OrderStatus v){status=v;}
    public String getPaymentStatusRef(){return paymentStatusRef;} public void setPaymentStatusRef(String v){paymentStatusRef=v;}
    public BigDecimal getSubtotal(){return subtotal;} public void setSubtotal(BigDecimal v){subtotal=v;}
    public BigDecimal getDiscountTotal(){return discountTotal;} public void setDiscountTotal(BigDecimal v){discountTotal=v;}
    public BigDecimal getTaxTotal(){return taxTotal;} public void setTaxTotal(BigDecimal v){taxTotal=v;}
    public BigDecimal getShippingFee(){return shippingFee;} public void setShippingFee(BigDecimal v){shippingFee=v;}
    public BigDecimal getGrandTotal(){return grandTotal;} public void setGrandTotal(BigDecimal v){grandTotal=v;}
    public String getCurrency(){return currency;} public void setCurrency(String v){currency=v;}
    public String getShippingAddressSnapshot(){return shippingAddressSnapshot;} public void setShippingAddressSnapshot(String v){shippingAddressSnapshot=v;}
    public String getRefundStatus(){return refundStatus;} public void setRefundStatus(String v){refundStatus=v;}
    public long getVersion(){return version;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
    public List<OrderItem> getItems(){return items;} public void addItem(OrderItem item){items.add(item); item.setOrder(this);}
}
