package com.meridian.hms.mail;

/** Delivers one message, or throws. Implementations must never log the recipient, body or credentials. */
public interface EmailSender {

    void send(String to, EmailMessage message) throws DeliveryException;

    record EmailMessage(String subject, String text, String html) {
    }

    class DeliveryException extends Exception {
        public DeliveryException(String message) {
            super(message);
        }
    }
}
