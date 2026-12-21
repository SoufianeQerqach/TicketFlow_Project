package com.ticketflow.notificationservice.channel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Demo adapter: writes the message to the log instead of calling a mail provider, so the project
 * runs without secrets or a commercial provider (§1). The body is not logged (personal content).
 */
@Component
public class LogEmailChannel implements EmailChannel {

    private static final Logger log = LoggerFactory.getLogger(LogEmailChannel.class);

    @Override
    public void send(String recipient, String subject, String body) {
        log.info("[EMAIL demo] to={} subject=\"{}\" ({} chars)", recipient, subject, body.length());
    }
}
