package com.alphadraft.skeleton.research;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

// A company description an admin wrote, shown instead of the one in stock-blurbs.json. Deleting the
// row brings the original back.
@Entity
@Table(name = "stock_blurb_overrides")
public class BlurbOverride {

    static final int MAX_LENGTH = 600;

    @Id
    private String ticker;

    @Column(nullable = false, length = MAX_LENGTH)
    private String blurb;

    @Column(nullable = false)
    private Instant updatedAt;

    @Column(nullable = false)
    private String updatedBy;

    protected BlurbOverride() {
    }

    public BlurbOverride(String ticker, String blurb, Instant updatedAt, String updatedBy) {
        this.ticker = ticker;
        this.blurb = blurb;
        this.updatedAt = updatedAt;
        this.updatedBy = updatedBy;
    }

    public String getTicker() { return ticker; }
    public String getBlurb() { return blurb; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBy() { return updatedBy; }
}
