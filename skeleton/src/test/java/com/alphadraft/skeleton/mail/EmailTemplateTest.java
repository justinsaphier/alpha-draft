package com.alphadraft.skeleton.mail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// The HTML version of a plain message: buttons, escaping, the small print and the mail headers.
class EmailTemplateTest {

    private static final String BODY = "Hi <b>Alex</b>,\n\nOpen the draft room: https://site.example/leagues/3/draft?a=1&b=2"
            + EmailTemplate.FOOTER_MARK + "Turn these off: https://site.example/unsubscribe?token=12.TRADES.abc_-9";

    @Test
    void aLabelledLinkBecomesAButtonAndTextIsEscaped() {
        EmailMessage message = EmailTemplate.build("a@example.com", "Your pick", BODY, "");

        assertEquals(BODY, message.text());
        assertTrue(message.html().contains("Hi &lt;b&gt;Alex&lt;/b&gt;,"));
        assertTrue(message.html().contains("href=\"https://site.example/leagues/3/draft?a=1&amp;b=2\""));
        assertTrue(message.html().contains(">Open the draft room</a>"));
        assertFalse(message.html().contains("-- "));
    }

    @Test
    void mailAppsGetAnUnsubscribeHeaderWithOneClickWhenTheBackendAddressIsKnown() {
        assertEquals("<https://site.example/unsubscribe?token=12.TRADES.abc_-9>",
                EmailTemplate.build("a@example.com", "s", BODY, "").headers().get("List-Unsubscribe"));

        var withApi = EmailTemplate.build("a@example.com", "s", BODY, "https://api.example").headers();
        assertEquals("<https://api.example/auth/unsubscribe?token=12.TRADES.abc_-9>", withApi.get("List-Unsubscribe"));
        assertEquals("List-Unsubscribe=One-Click", withApi.get("List-Unsubscribe-Post"));
    }

    @Test
    void accountEmailHasNoUnsubscribeHeaderAndASubjectCannotAddHeaders() {
        EmailMessage message = EmailTemplate.build("a@example.com", "My league\r\nBcc: x@example.com", "Hello", "https://api.example");
        assertTrue(message.headers().isEmpty());
        assertEquals("My league Bcc: x@example.com", message.subject());
    }
}
