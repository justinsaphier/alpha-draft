package com.alphadraft.skeleton.mail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// What the Brevo and Resend senders put on the wire, and which failures are worth another try.
class HttpApiEmailSenderTest {

    private static final String KEY = "secret-key-123";
    private static final EmailMessage MESSAGE = new EmailMessage("player@example.com", "Hello", "Plain words",
            "<p>Words</p>", Map.of("List-Unsubscribe", "<https://x.example/u>"));

    private final FakeMailServer server = new FakeMailServer();

    @AfterEach
    void stop() {
        server.close();
    }

    private BrevoEmailSender brevo(Duration timeout) {
        return new BrevoEmailSender(server.url(), KEY, "owner@example.com", "Alpha Draft", timeout);
    }

    @Test
    void brevoGetsItsKeyHeaderAndBothVersionsOfTheMessage() {
        brevo(Duration.ofSeconds(5)).send(MESSAGE);

        FakeMailServer.Request request = server.next(1);
        assertEquals("POST", request.method());
        assertEquals("/v3/smtp/email", request.path());
        assertEquals(KEY, request.apiKey());
        assertEquals("owner@example.com", JsonPath.read(request.body(), "$.sender.email"));
        assertEquals("Alpha Draft", JsonPath.read(request.body(), "$.sender.name"));
        assertEquals("player@example.com", JsonPath.read(request.body(), "$.to[0].email"));
        assertEquals("Hello", JsonPath.read(request.body(), "$.subject"));
        assertEquals("<p>Words</p>", JsonPath.read(request.body(), "$.htmlContent"));
        assertEquals("Plain words", JsonPath.read(request.body(), "$.textContent"));
        assertEquals("<https://x.example/u>", JsonPath.read(request.body(), "$.headers['List-Unsubscribe']"));
    }

    @Test
    void resendGetsABearerKeyAndAFullFromAddress() {
        new ResendEmailSender(server.url(), KEY, "league@example.com", "Alpha Draft", Duration.ofSeconds(5)).send(MESSAGE);

        FakeMailServer.Request request = server.next(1);
        assertEquals("Bearer " + KEY, request.authorization());
        assertEquals("Alpha Draft <league@example.com>", JsonPath.read(request.body(), "$.from"));
        assertEquals(List.of("player@example.com"), JsonPath.read(request.body(), "$.to"));
        assertEquals("Plain words", JsonPath.read(request.body(), "$.text"));
    }

    @Test
    void aRefusedKeyIsPermanentAndNeverPrinted() {
        server.answerNext(401, "{\"message\":\"Key not found: " + KEY + "\"}");

        EmailSendException e = assertThrows(EmailSendException.class, () -> brevo(Duration.ofSeconds(5)).send(MESSAGE));

        assertFalse(e.isTemporary());
        assertTrue(e.getMessage().contains("401") && e.getMessage().contains("Key not found"), e.getMessage());
        assertFalse(e.getMessage().contains(KEY), e.getMessage());
    }

    @Test
    void aBusyOrBrokenProviderIsTemporary() {
        for (int status : new int[] {429, 500, 503}) {
            server.answerNext(status, "{}");
            assertTrue(assertThrows(EmailSendException.class, () -> brevo(Duration.ofSeconds(5)).send(MESSAGE)).isTemporary(),
                    "status " + status);
        }
    }

    @Test
    void aSlowProviderTimesOutAndIsTemporary() {
        server.answerNext(201, "{}", 2_000);
        assertTrue(assertThrows(EmailSendException.class, () -> brevo(Duration.ofMillis(300)).send(MESSAGE)).isTemporary());
    }
}
