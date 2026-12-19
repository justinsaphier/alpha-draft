package com.alphadraft.skeleton.price.live;

import java.time.Instant;

// A "status" event on /prices/live/stream, sent when the feed connects or disconnects or the
// market session changes.
public record LiveStatus(Instant asOf, MarketSession session, String source, boolean connected) {

    // Equal apart from asOf: nothing worth announcing has changed.
    boolean sameAs(LiveStatus other) {
        return other != null && session == other.session && connected == other.connected
                && source.equals(other.source);
    }
}
