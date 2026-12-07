package com.alphadraft.skeleton.price;

// Published by PriceRefreshService when a refresh run finishes without a whole-run failure.
// stored is how many new closing prices the run saved.
public record PriceRefreshFinished(int stored) {
}
