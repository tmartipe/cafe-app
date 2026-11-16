package mana.backend.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import mana.backend.config.properties.TransactionalMailProperties;
import mana.backend.model.MemberAccount;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

/** Emails transaccionales en es-AR, con versión HTML y de texto. En local llegan a Mailpit. */
@Service
public class MailService {

    private final JavaMailSender sender;
    private final TransactionalMailProperties properties;

    public MailService(JavaMailSender sender, TransactionalMailProperties properties) {
        this.sender = sender;
        this.properties = properties;
    }

    /** Código para verificar el email (AUTH-R2). */
    public void sendVerificationCode(MemberAccount member, String code) {
        String name = member.firstName() == null ? "" : " " + member.firstName();
        String text = """
                ¡Hola%s!

                Tu código para verificar el email en Maná App es:

                %s

                Vence en 30 minutos. Si no creaste una cuenta en Maná App, ignorá este email.
                """.formatted(name, code);
        String html = """
                <!doctype html>
                <html lang="es-AR"><body style="font-family: sans-serif; color: #3b2a20;">
                  <p>¡Hola%s!</p>
                  <p>Tu código para verificar el email en Maná App es:</p>
                  <p style="font-size: 32px; font-weight: bold; letter-spacing: 6px;">%s</p>
                  <p>Vence en 30 minutos. Si no creaste una cuenta en Maná App, ignorá este email.</p>
                </body></html>
                """.formatted(HtmlUtils.htmlEscape(name), code);
        send(member.email(), "Tu código de verificación: " + code, text, html);
    }

    private void send(String to, String subject, String text, String html) {
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(properties.from());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text, html);
        } catch (MessagingException e) {
            throw new IllegalStateException("No se pudo armar el email", e);
        }
        sender.send(message);
    }
}
