package dev.springbox.order.order;

public enum OrderStatus {
    NEW,
    PENDING_PAYMENT,
    PAID,
    PROCESSING,
    SHIPPED,
    DELIVERED,
    CANCELLED
}
