package com.alphadraft.skeleton.mail;

import java.util.Map;

// One finished email: plain text and HTML versions of the same words, plus any extra mail headers
// (List-Unsubscribe). Built by EmailTemplate.
public record EmailMessage(String to, String subject, String text, String html, Map<String, String> headers) {

    public EmailMessage {
        headers = Map.copyOf(headers);
    }
}
