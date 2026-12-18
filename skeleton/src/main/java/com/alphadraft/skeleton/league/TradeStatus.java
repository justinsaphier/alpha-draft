package com.alphadraft.skeleton.league;

// PROPOSED: waiting for an answer. ACCEPTED: agreed, in the commissioner's 24-hour review. EXECUTED:
// the rosters changed. The rest are ways an offer ends without a trade: REJECTED by the other team,
// CANCELLED by its proposer or because a stock in it moved, EXPIRED unanswered, VETOED in review.
public enum TradeStatus {
    PROPOSED, ACCEPTED, REJECTED, CANCELLED, EXPIRED, EXECUTED, VETOED;

    public boolean isOpen() {
        return this == PROPOSED || this == ACCEPTED;
    }
}
