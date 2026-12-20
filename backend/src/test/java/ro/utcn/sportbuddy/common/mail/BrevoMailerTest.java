package ro.utcn.sportbuddy.common.mail;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BrevoMailerTest {

    @Test
    void isConfiguredOnlyWithAnApiKey() {
        assertFalse(new BrevoMailer("", "http://localhost").isConfigured());
        assertFalse(new BrevoMailer("   ", "http://localhost").isConfigured());
        assertFalse(new BrevoMailer(null, "http://localhost").isConfigured());
        assertTrue(new BrevoMailer("xkeysib-abc", "http://localhost").isConfigured());
    }

    @Test
    void senderIsParsedFromNameAndAddress() {
        BrevoMailer.Sender s = BrevoMailer.parseSender("SportBuddy Echipa <echipa@exemplu.ro>");
        assertEquals("SportBuddy Echipa", s.name());
        assertEquals("echipa@exemplu.ro", s.email());
    }

    @Test
    void senderWithQuotedNameLosesTheQuotes() {
        BrevoMailer.Sender s = BrevoMailer.parseSender("\"SportBuddy\" <echipa@exemplu.ro>");
        assertEquals("SportBuddy", s.name());
    }

    @Test
    void senderFromPlainAddressGetsTheDefaultName() {
        BrevoMailer.Sender s = BrevoMailer.parseSender("echipa@exemplu.ro");
        assertEquals("SportBuddy", s.name());
        assertEquals("echipa@exemplu.ro", s.email());
    }

    @Test
    void missingSenderIsRefused() {
        assertThrows(IllegalStateException.class, () -> BrevoMailer.parseSender(""));
        assertThrows(IllegalStateException.class, () -> BrevoMailer.parseSender(null));
    }

    @Test
    void payloadHasTheFieldsBrevoExpects() {
        Map<String, Object> p = BrevoMailer.payload(new BrevoMailer.Sender("SportBuddy", "a@b.ro"),
                "jucator@exemplu.ro", "Subiect", "<p>Salut</p>", "Salut");

        assertEquals(Map.of("name", "SportBuddy", "email", "a@b.ro"), p.get("sender"));
        assertEquals(List.of(Map.of("email", "jucator@exemplu.ro")), p.get("to"));
        assertEquals("Subiect", p.get("subject"));
        assertEquals("<p>Salut</p>", p.get("htmlContent"));
        assertEquals("Salut", p.get("textContent"));
    }
}
