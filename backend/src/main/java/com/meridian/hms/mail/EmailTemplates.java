package com.meridian.hms.mail;

import com.meridian.hms.mail.EmailSender.EmailMessage;
import org.springframework.web.util.HtmlUtils;

/** Every email the application sends. Names are user input, so HTML is always escaped. */
public final class EmailTemplates {

    private EmailTemplates() {
    }

    public static EmailMessage verification(String name, String code, long minutes) {
        return withCode("Your Meridian verification code", name,
                "Use this code to confirm your email address and finish creating your Meridian account.", code, minutes);
    }

    public static EmailMessage passwordReset(String name, String code, long minutes) {
        return withCode("Reset your Meridian password", name,
                "Use this code to choose a new password for your Meridian account.", code, minutes);
    }

    public static EmailMessage invitation(String name, String code, long minutes) {
        return withCode("Set up your Meridian account", name,
                "Meridian Hospital created an account for you. Open the Meridian site, choose 'Forgot password?' then "
                        + "'I already have a code', and enter this code to set your own password. "
                        + "If the code has expired, request a new one there.", code, minutes);
    }

    public static EmailMessage reviewed(String name, boolean approved) {
        return approved
                ? plain("Your Meridian staff access is approved", name,
                "A hospital administrator approved your application. You can now sign in to your workspace.")
                : plain("Your Meridian staff application", name,
                "A hospital administrator reviewed your application and did not approve it. "
                        + "Please contact the hospital administration for details.");
    }

    private static EmailMessage withCode(String subject, String name, String purpose, String code, long minutes) {
        String ending = "This code expires in " + minutes + " minutes. Never share it with anyone. "
                + "If this was not you, ignore this email.";
        String text = "Hello " + name + ",\n\n" + purpose + "\n\nCode: " + code + "\n\n" + ending + "\n\nMeridian Hospital";
        return new EmailMessage(subject, text, html(name, purpose,
                "<p style=\"font-size:28px;font-weight:700;letter-spacing:6px;margin:24px 0\">" + code + "</p>", ending));
    }

    private static EmailMessage plain(String subject, String name, String body) {
        return new EmailMessage(subject, "Hello " + name + ",\n\n" + body + "\n\nMeridian Hospital",
                html(name, body, "", ""));
    }

    private static String html(String name, String body, String middle, String ending) {
        return "<div style=\"font-family:Arial,sans-serif;color:#203e56;max-width:520px\"><h2>Meridian Hospital</h2><p>Hello "
                + HtmlUtils.htmlEscape(name) + ",</p><p>" + HtmlUtils.htmlEscape(body) + "</p>" + middle
                + "<p style=\"color:#61788a\">" + ending + "</p></div>";
    }
}
