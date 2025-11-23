package com.openshop.orderservice.model;

public enum OrderStatus {
    CREATED,
    STOCK_RESERVED,
    STOCK_FAILED,
    PAYMENT_PENDING,
    PAID,
    PAYMENT_FAILED,
    SHIPPING_PENDING,
    SHIPPED,
    SHIPPING_FAILED,
    CANCELLED,
    COMPLETED
}

