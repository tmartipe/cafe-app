package mana.backend.support;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** {@code JavaMailSender} de tests: guarda los mensajes en vez de mandarlos por SMTP. */
public class CapturingMailSender extends JavaMailSenderImpl {

    private static final Pattern CODE = Pattern.compile("(\\d{6})$");
    private final List<MimeMessage> sent = Collections.synchronizedList(new ArrayList<>());

    @Override
    protected void doSend(MimeMessage[] mimeMessages, Object[] originalMessages) {
        sent.addAll(List.of(mimeMessages));
    }

    public List<MimeMessage> sentTo(String email) {
        synchronized (sent) {
            return sent.stream().filter(m -> recipient(m).equalsIgnoreCase(email)).toList();
        }
    }

    /** Último código de verificación enviado a {@code email} (sale del asunto). */
    public Optional<String> lastCodeFor(String email) {
        List<MimeMessage> messages = sentTo(email);
        if (messages.isEmpty()) {
            return Optional.empty();
        }
        try {
            Matcher matcher = CODE.matcher(messages.getLast().getSubject());
            return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
        } catch (MessagingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String recipient(MimeMessage message) {
        try {
            return ((InternetAddress) message.getAllRecipients()[0]).getAddress();
        } catch (MessagingException e) {
            throw new IllegalStateException(e);
        }
    }
}
