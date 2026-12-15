package com.revocart.orderfulfillment.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity @Table(name="order_items")
public class OrderItem {
    @Id private UUID id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="order_id", nullable=false) private Order order;
    @Column(name="product_id") private UUID productId;
    private String sku;
    @Column(name="title_snapshot", nullable=false) private String titleSnapshot;
    @Column(name="product_type", nullable=false) private String productType;
    @Column(name="refurbishment_grade") private String refurbishmentGrade;
    private int quantity;
    @Column(name="unit_price", precision=19, scale=2, nullable=false) private BigDecimal unitPrice;
    @Column(name="discount_amount", precision=19, scale=2, nullable=false) private BigDecimal discountAmount;
    @Column(name="line_total", precision=19, scale=2, nullable=false) private BigDecimal lineTotal;
    public UUID getId(){return id;} public void setId(UUID v){id=v;}
    public Order getOrder(){return order;} public void setOrder(Order v){order=v;}
    public UUID getProductId(){return productId;} public void setProductId(UUID v){productId=v;}
    public String getSku(){return sku;} public void setSku(String v){sku=v;}
    public String getTitleSnapshot(){return titleSnapshot;} public void setTitleSnapshot(String v){titleSnapshot=v;}
    public String getProductType(){return productType;} public void setProductType(String v){productType=v;}
    public String getRefurbishmentGrade(){return refurbishmentGrade;} public void setRefurbishmentGrade(String v){refurbishmentGrade=v;}
    public int getQuantity(){return quantity;} public void setQuantity(int v){quantity=v;}
    public BigDecimal getUnitPrice(){return unitPrice;} public void setUnitPrice(BigDecimal v){unitPrice=v;}
    public BigDecimal getDiscountAmount(){return discountAmount;} public void setDiscountAmount(BigDecimal v){discountAmount=v;}
    public BigDecimal getLineTotal(){return lineTotal;} public void setLineTotal(BigDecimal v){lineTotal=v;}
}
