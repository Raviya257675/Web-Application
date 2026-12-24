package com.meridian.hms.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Local development only: prints the message in the backend terminal instead of sending it. */
public class LogEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger("LOCAL-EMAIL");

    @Override
    public void send(String to, EmailMessage message) {
        log.info("\n----- EMAIL (local mode, not sent) -----\nTo: {}\nSubject: {}\n\n{}\n----------------------------------------",
                to, message.subject(), message.text());
    }
}
