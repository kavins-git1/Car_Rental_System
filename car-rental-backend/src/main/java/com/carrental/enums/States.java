package com.carrental.enums;

public final class States {
    private States() {}

    public enum Role { CUSTOMER, ADMIN, DEVELOPER }
    public enum Account { ACTIVE, BLOCKED }
    public enum Car { ACTIVE, INACTIVE, MAINTENANCE, ARCHIVED }
    public enum Booking { PENDING, CONFIRMED, COMPLETED, CANCELLED, REJECTED }
    public enum Payment { CREATED, PENDING, PAID, FAILED, REFUNDED }
}
