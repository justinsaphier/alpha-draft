package com.alphadraft.skeleton.mail;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Turns a plain message into an email with a text and an HTML version, so the code that writes
// messages only ever writes words. Three conventions, all of which read well as plain text:
//   - a blank line starts a new paragraph;
//   - a line "Choose a new password: https://…" becomes a button with that label;
//   - everything after a line "-- " is the small print at the foot (with the unsubscribe link).
// Everything else is escaped, so a team called "<b>" stays a team called "<b>".
public final class EmailTemplate {

    public static final String FOOTER_MARK = "\n\n-- \n";

    private static final Pattern BUTTON = Pattern.compile("^([^:\\n]{1,60}): (https?://\\S+)$");
    private static final Pattern LINK = Pattern.compile("https?://[^\\s<]+");

    private static final Pattern UNSUBSCRIBE = Pattern.compile("https?://\\S+/unsubscribe\\?token=([A-Za-z0-9._-]+)");

    private EmailTemplate() {
    }

    // apiUrl is the backend's public address, or blank when it is not known. With it, the mail app's own
    // "Unsubscribe" button works too: it POSTs to the backend (RFC 8058) without opening a page. Account
    // email, such as a password reset, has no unsubscribe link and so gets no such header.
    public static EmailMessage build(String to, String subject, String body, String apiUrl) {
        Map<String, String> headers = new HashMap<>();
        int mark = body.indexOf(FOOTER_MARK);
        Matcher unsubscribe = UNSUBSCRIBE.matcher(mark < 0 ? "" : body.substring(mark));
        if (unsubscribe.find()) {
            if (apiUrl == null || apiUrl.isBlank()) {
                headers.put("List-Unsubscribe", "<" + unsubscribe.group() + ">");
            } else {
                headers.put("List-Unsubscribe", "<" + apiUrl + "/auth/unsubscribe?token=" + unsubscribe.group(1) + ">");
                headers.put("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
            }
        }
        // A line break in a subject would let a league name add mail headers.
        String cleanSubject = subject.replaceAll("\\s+", " ").trim();
        return new EmailMessage(to, cleanSubject, body, html(cleanSubject, body), headers);
    }

    static String html(String subject, String body) {
        int mark = body.indexOf(FOOTER_MARK);
        String main = mark < 0 ? body : body.substring(0, mark);
        String footer = mark < 0 ? "" : body.substring(mark + FOOTER_MARK.length());

        StringBuilder out = new StringBuilder();
        out.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .append("<title>").append(escape(subject)).append("</title></head>")
                .append("<body style=\"margin:0;padding:0;background:#f6f3ea;\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f6f3ea;\">")
                .append("<tr><td align=\"center\" style=\"padding:24px 12px;\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"max-width:540px;background:#fffdf7;border:1px solid #e3dccb;border-top:3px solid #80652c;")
                .append("font-family:'Helvetica Neue',Arial,sans-serif;font-size:16px;line-height:1.5;color:#2f3d35;\">")
                .append("<tr><td style=\"padding:24px 28px 4px;font-size:13px;font-weight:bold;letter-spacing:1px;color:#80652c;\">ALPHA DRAFT</td></tr>")
                .append("<tr><td style=\"padding:4px 28px 24px;\">");
        for (String paragraph : main.strip().split("\\n\\s*\\n")) {
            out.append(paragraph(paragraph));
        }
        out.append("</td></tr></table>");
        if (!footer.isBlank()) {
            out.append("<p style=\"max-width:540px;margin:16px auto 0;font-family:'Helvetica Neue',Arial,sans-serif;")
                    .append("font-size:12px;line-height:1.5;color:#5f6c64;\">").append(inline(footer.strip())).append("</p>");
        }
        return out.append("</td></tr></table></body></html>").toString();
    }

    private static String paragraph(String text) {
        Matcher button = BUTTON.matcher(text.strip());
        if (button.matches()) {
            String url = escape(button.group(2));
            return "<p style=\"margin:20px 0;\"><a href=\"" + url + "\" style=\"display:inline-block;padding:12px 20px;"
                    + "background:#80652c;color:#ffffff;font-weight:bold;text-decoration:none;border-radius:4px;\">"
                    + escape(button.group(1)) + "</a></p>";
        }
        return "<p style=\"margin:14px 0;\">" + inline(text.strip()) + "</p>";
    }

    // Escapes the text, keeps its line breaks, and turns bare addresses into links.
    private static String inline(String text) {
        StringBuilder out = new StringBuilder();
        Matcher link = LINK.matcher(text);
        int from = 0;
        while (link.find()) {
            String url = escape(link.group());
            out.append(escape(text.substring(from, link.start())))
                    .append("<a href=\"").append(url).append("\" style=\"color:#80652c;\">").append(url).append("</a>");
            from = link.end();
        }
        return out.append(escape(text.substring(from))).toString().replace("\n", "<br>");
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
