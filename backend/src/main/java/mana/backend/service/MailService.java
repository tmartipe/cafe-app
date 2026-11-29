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

    /** Código para recuperar la contraseña (AUTH-R9). El asunto termina con el código, como el de verificación. */
    public void sendPasswordResetCode(MemberAccount member, String code) {
        String name = greetingName(member);
        String text = """
                ¡Hola%s!

                Tu código para crear una contraseña nueva en Maná App es:

                %s

                Vence en 15 minutos. Si no lo pediste, ignorá este email: tu contraseña sigue siendo la misma.
                """.formatted(name, code);
        String html = """
                <!doctype html>
                <html lang="es-AR"><body style="font-family: sans-serif; color: #3b2a20;">
                  <p>¡Hola%s!</p>
                  <p>Tu código para crear una contraseña nueva en Maná App es:</p>
                  <p style="font-size: 32px; font-weight: bold; letter-spacing: 6px;">%s</p>
                  <p>Vence en 15 minutos. Si no lo pediste, ignorá este email: tu contraseña sigue siendo la misma.</p>
                </body></html>
                """.formatted(HtmlUtils.htmlEscape(name), code);
        send(member.email(), "Tu código para recuperar la contraseña: " + code, text, html);
    }

    /** AUTH-R9b: pidió recuperar la contraseña, pero su cuenta no tiene: entra con {@code provider}. */
    public void sendSocialOnlyAccount(MemberAccount member, String provider) {
        String name = greetingName(member);
        String text = """
                ¡Hola%s!

                Pediste recuperar la contraseña de Maná App, pero tu cuenta no tiene contraseña: usa %s para iniciar sesión.

                En la app tocá "Continuar con %s" con la misma cuenta. Si no lo pediste, ignorá este email.
                """.formatted(name, provider, provider);
        String html = """
                <!doctype html>
                <html lang="es-AR"><body style="font-family: sans-serif; color: #3b2a20;">
                  <p>¡Hola%s!</p>
                  <p>Pediste recuperar la contraseña de Maná App, pero tu cuenta no tiene contraseña: usa <strong>%s</strong>
                  para iniciar sesión.</p>
                  <p>En la app tocá "Continuar con %s" con la misma cuenta. Si no lo pediste, ignorá este email.</p>
                </body></html>
                """.formatted(HtmlUtils.htmlEscape(name), provider, provider);
        send(member.email(), "Tu cuenta usa " + provider + " para iniciar sesión", text, html);
    }

    private static String greetingName(MemberAccount member) {
        return member.firstName() == null ? "" : " " + member.firstName();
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
