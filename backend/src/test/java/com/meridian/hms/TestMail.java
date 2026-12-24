package com.meridian.hms;

import com.meridian.hms.mail.EmailSender;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Captures email instead of sending it. */
@TestConfiguration
public class TestMail {

    @Bean
    @Primary
    Inbox inbox() {
        return new Inbox();
    }

    public record Sent(String to, EmailSender.EmailMessage message) {
    }

    public static class Inbox implements EmailSender {
        private final List<Sent> sent = new CopyOnWriteArrayList<>();
        public volatile boolean failing;

        @Override
        public void send(String to, EmailMessage message) throws DeliveryException {
            if (failing) throw new DeliveryException("test failure");
            sent.add(new Sent(to, message));
        }

        public List<Sent> to(String email) {
            return sent.stream().filter(s -> s.to().equalsIgnoreCase(email)).toList();
        }

        /** Background mail arrives shortly after the request, so wait for the expected count. */
        public Sent await(String email, int count) throws InterruptedException {
            for (int i = 0; i < 200 && to(email).size() < count; i++) Thread.sleep(25);
            List<Sent> found = to(email);
            if (found.size() < count) throw new AssertionError("Expected " + count + " emails, got " + found.size());
            return found.get(count - 1);
        }

        public static String code(Sent sent) {
            Matcher matcher = Pattern.compile("Code: (\\d{6})").matcher(sent.message().text());
            if (!matcher.find()) throw new AssertionError("No code in email");
            return matcher.group(1);
        }

        public String latestCode(String email) {
            List<Sent> found = to(email);
            return code(found.get(found.size() - 1));
        }
    }
}
