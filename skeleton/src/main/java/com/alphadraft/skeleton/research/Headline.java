package com.alphadraft.skeleton.research;

import java.time.Instant;

// One news story about a company: only what is needed to credit it and link to it.
public record Headline(String title, String source, String url, Instant at) {
}
