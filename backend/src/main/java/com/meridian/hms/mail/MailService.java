package com.meridian.hms.mail;

import com.meridian.hms.common.ApiException;
import com.meridian.hms.domain.EmailSend;
import com.meridian.hms.mail.EmailSender.DeliveryException;
import com.meridian.hms.mail.EmailSender.EmailMessage;
import com.meridian.hms.repository.EmailSendRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Sending limits and delivery. Call it outside a database transaction: delivery is a network request. */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final EmailSender sender;
    private final EmailSendRepository sends;
    private final TransactionTemplate tx;
    private final int dailyLimit;
    private final int hourlyPerAddress;
    private final int cooldownSeconds;
    /** One background worker with a bounded queue, so a burst cannot exhaust memory. */
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(100), r -> {
        Thread thread = new Thread(r, "mail");
        thread.setDaemon(true);
        return thread;
    }, new ThreadPoolExecutor.AbortPolicy());

    public MailService(EmailSender sender, EmailSendRepository sends, PlatformTransactionManager transactions,
                       @Value("${app.mail.daily-limit}") int dailyLimit,
                       @Value("${app.mail.hourly-per-address}") int hourlyPerAddress,
                       @Value("${app.mail.cooldown-seconds}") int cooldownSeconds) {
        this.sender = sender;
        this.sends = sends;
        this.tx = new TransactionTemplate(transactions);
        this.dailyLimit = dailyLimit;
        this.hourlyPerAddress = hourlyPerAddress;
        this.cooldownSeconds = cooldownSeconds;
        this.worker.allowCoreThreadTimeOut(true);
    }

    public int cooldownSeconds() {
        return cooldownSeconds;
    }

    /**
     * Checks the limits and records the send. Synchronized because the application runs as one instance;
     * without it two simultaneous requests could both pass the check.
     */
    public synchronized void reserve(String email, boolean requested) {
        tx.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now();
            sends.deleteOlderThan(now.minusDays(1));
            if (requested) {
                if (sends.countByEmailAndRequestedTrueAndSentAtAfter(email, now.minusSeconds(cooldownSeconds)) > 0) {
                    throw tooSoon("Please wait " + cooldownSeconds + " seconds before requesting another code.");
                }
                if (sends.countByEmailAndRequestedTrueAndSentAtAfter(email, now.minusHours(1)) >= hourlyPerAddress) {
                    throw tooSoon("Too many codes were requested for this email address. Try again in an hour.");
                }
            }
            if (sends.countBySentAtAfter(now.minusDays(1)) >= dailyLimit) {
                log.warn("Daily email limit reached");
                throw unavailable();
            }
            sends.save(new EmailSend(email, requested));
        });
    }

    /** Delivers now. A failure is reported to the caller, never hidden. */
    public void deliver(String email, EmailMessage message) {
        try {
            sender.send(email, message);
        } catch (DeliveryException e) {
            throw unavailable();
        }
    }

    /** Best effort, after the current transaction commits. Used where failure must not undo the action. */
    public void sendLater(String email, EmailMessage message) {
        runLater(() -> {
            reserve(email, false);
            deliver(email, message);
        });
    }

    /** Runs email work on the background thread, after the current transaction commits if there is one. */
    public void runLater(Runnable work) {
        Runnable queue = () -> {
            try {
                worker.execute(() -> {
                    try {
                        work.run();
                    } catch (Exception e) {
                        log.warn("A background email was not sent: {}",
                                e instanceof ApiException api ? api.code() : e.getClass().getSimpleName());
                    }
                });
            } catch (java.util.concurrent.RejectedExecutionException e) {
                log.warn("Email queue is full; a message was dropped");
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    queue.run();
                }
            });
        } else {
            queue.run();
        }
    }

    private static ApiException tooSoon(String message) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RESEND_TOO_SOON", message);
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "MAIL_UNAVAILABLE",
                "We could not send the email right now. Please try again later.");
    }

    @PreDestroy
    void stop() {
        worker.shutdown();
    }
}
