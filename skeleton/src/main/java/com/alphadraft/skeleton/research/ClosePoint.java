package com.alphadraft.skeleton.research;

import java.math.BigDecimal;
import java.time.LocalDate;

// One daily close on a chart.
public record ClosePoint(LocalDate date, BigDecimal close) {
}
