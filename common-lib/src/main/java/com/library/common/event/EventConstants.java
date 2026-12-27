package com.library.common.event;

public final class EventConstants {
    public static final String EXCHANGE_LIBRARY_EVENTS = "library.events";
    public static final String EXCHANGE_DLX = "library.dlx";

    public static final String ROUTING_CIRCULATION_BORROWED = "circulation.borrowed";
    public static final String ROUTING_CIRCULATION_RENEWED = "circulation.renewed";
    public static final String ROUTING_CIRCULATION_RETURNED = "circulation.returned";
    public static final String ROUTING_CIRCULATION_DUE_SOON = "circulation.due_soon";
    public static final String ROUTING_CIRCULATION_OVERDUE = "circulation.overdue";
    public static final String ROUTING_FINE_CREATED = "fine.created";

    public static final String QUEUE_FINE_CIRCULATION = "fine.circulation.queue";
    public static final String QUEUE_NOTIFICATION_EVENTS = "notification.events.queue";
    public static final String QUEUE_DEAD_LETTER = "library.dlq";

    private EventConstants() {
    }
}
