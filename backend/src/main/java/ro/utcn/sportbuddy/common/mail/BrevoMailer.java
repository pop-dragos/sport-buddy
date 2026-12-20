package ro.utcn.sportbuddy.common.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Trimite emailuri prin API-ul HTTPS Brevo. Serviciile gratuite de hosting (Render) blochează porturile SMTP,
// deci Gmail prin SMTP nu merge acolo. Activ doar dacă app.mail.brevo.api-key e setat.
@Component
public class BrevoMailer {

    private static final Pattern NAME_AND_ADDRESS = Pattern.compile("^\\s*(.*?)\\s*<([^<>]+)>\\s*$");
    private static final String DEFAULT_SENDER_NAME = "SportBuddy";

    record Sender(String name, String email) {}

    private final String apiKey;
    private final RestClient client;

    public BrevoMailer(@Value("${app.mail.brevo.api-key:}") String apiKey,
                       @Value("${app.mail.brevo.url:https://api.brevo.com/v3/smtp/email}") String url) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(10_000);
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    // Aruncă o excepție dacă Brevo refuză cererea; MailService o prinde și o scrie în log.
    public void send(String from, String to, String subject, String html, String text) {
        Map<String, Object> body = payload(parseSender(from), to, subject, html, text);
        client.post()
                .contentType(MediaType.APPLICATION_JSON)
                .header("api-key", apiKey)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    // „SportBuddy <adresa@exemplu.ro>” sau doar „adresa@exemplu.ro”
    static Sender parseSender(String from) {
        if (from == null || from.isBlank()) {
            throw new IllegalStateException("app.mail.from lipsește: Brevo cere o adresă de expeditor verificată.");
        }
        Matcher m = NAME_AND_ADDRESS.matcher(from);
        if (m.matches()) {
            String name = m.group(1).replaceAll("^\"|\"$", "").trim();
            return new Sender(name.isEmpty() ? DEFAULT_SENDER_NAME : name, m.group(2).trim());
        }
        return new Sender(DEFAULT_SENDER_NAME, from.trim());
    }

    static Map<String, Object> payload(Sender sender, String to, String subject, String html, String text) {
        return Map.of(
                "sender", Map.of("name", sender.name(), "email", sender.email()),
                "to", List.of(Map.of("email", to)),
                "subject", subject,
                "htmlContent", html,
                "textContent", text);
    }
}
