package com.ticketflow.notificationservice.channel;

/** Channel adapter port (e-mail today, Telegram later): channels only execute what the adapter allows. */
public interface EmailChannel {

    /** Sends one message. Any exception means "not delivered" and triggers a bounded retry. */
    void send(String recipient, String subject, String body);
}
