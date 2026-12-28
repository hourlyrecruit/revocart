package com.revocart.identity.service;

import jakarta.mail.MessagingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import jakarta.mail.internet.MimeMessage;

@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final String fromName;

    public MailService(JavaMailSender mailSender,
                       @Value("${revocart.mail.from:}") String from,
                       @Value("${revocart.mail.from-name:RevoCart}") String fromName) {
        this.mailSender = mailSender;
        this.from = from;
        this.fromName = fromName;
    }

    public void sendOtpEmail(String to, String otpCode, long ttlMinutes) {
        if (to == null || to.isBlank()) {
            return;
        }
        if (from == null || from.isBlank()) {
            log.warn("OTP email delivery skipped: sender address is not configured.");
            return;
        }
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, "UTF-8");
            helper.setFrom(from, fromName == null ? "" : fromName);
            helper.setTo(to);
            helper.setSubject("Your RevoCart verification code");
            helper.setText("Your verification code is " + otpCode + ". It expires in "
                    + Math.max(1, ttlMinutes) + " minutes.", false);
            mailSender.send(mime);
            log.info("OTP email sent to {}", to);
        } catch (MessagingException | java.io.UnsupportedEncodingException ex) {
            log.warn("OTP email delivery failed for {}: {}", to, ex.getClass().getSimpleName());
        } catch (RuntimeException ex) {
            log.warn("OTP email delivery failed for {}: {}", to, ex.getClass().getSimpleName());
        }
    }
}
