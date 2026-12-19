package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.price.live.FinnhubMessage.Trade;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class FinnhubMessageParserTest {

    private final FinnhubMessageParser parser = new FinnhubMessageParser();

    @Test
    void readsTradesWithExactDecimalPrices() {
        FinnhubMessage message = parser.parse("{\"type\":\"trade\",\"data\":["
                + "{\"s\":\"AAPL\",\"p\":234.12,\"t\":1700000000000,\"v\":100,\"c\":[\"1\"]},"
                + "{\"s\":\"BRK.B\",\"p\":0.1,\"t\":1700000000123,\"v\":5}]}");

        FinnhubMessage.Trades trades = assertInstanceOf(FinnhubMessage.Trades.class, message);
        assertEquals(List.of(
                new Trade("AAPL", new BigDecimal("234.12"), Instant.ofEpochMilli(1700000000000L)),
                new Trade("BRK.B", new BigDecimal("0.1"), Instant.ofEpochMilli(1700000000123L))), trades.trades());
    }

    @Test
    void dropsOnlyTheBadEntriesOfATradeMessage() {
        FinnhubMessage message = parser.parse("{\"type\":\"trade\",\"data\":["
                + "{\"s\":\"AAPL\",\"p\":\"234.12\",\"t\":1700000000000},"   // price as a string
                + "{\"p\":10,\"t\":1700000000000},"                           // no symbol
                + "{\"s\":\"MSFT\",\"p\":-1,\"t\":1700000000000},"            // negative price
                + "{\"s\":\"NVDA\",\"p\":181.5,\"t\":17000000000000000000000},"  // a time out of range
                + "{\"s\":\"TSLA\",\"p\":250,\"t\":0},"                        // no time
                + "\"junk\","
                + "{\"s\":\"XOM\",\"p\":111.5,\"t\":1700000000500}]}");

        FinnhubMessage.Trades trades = assertInstanceOf(FinnhubMessage.Trades.class, message);
        assertEquals(1, trades.trades().stream().filter(t -> t.symbol().equals("XOM")).count());
        assertTrue(trades.trades().stream().noneMatch(t -> List.of("AAPL", "MSFT", "NVDA", "TSLA").contains(t.symbol())));
    }

    @Test
    void readsPingsErrorsAndOtherTypes() {
        assertInstanceOf(FinnhubMessage.Ping.class, parser.parse("{\"type\":\"ping\"}"));
        FinnhubMessage.Error error = assertInstanceOf(FinnhubMessage.Error.class,
                parser.parse("{\"type\":\"error\",\"msg\":\"Invalid symbol ZZZZ\"}"));
        assertEquals("Invalid symbol ZZZZ", error.message());
        assertFalse(error.isSymbolLimit());
        assertEquals(new FinnhubMessage.Ignored("news"), parser.parse("{\"type\":\"news\",\"data\":[]}"));
    }

    @Test
    void recognisesSymbolLimitErrors() {
        assertTrue(new FinnhubMessage.Error("Subscribing to too many symbols").isSymbolLimit());
        assertTrue(new FinnhubMessage.Error("Symbol limit reached for your plan").isSymbolLimit());
        assertFalse(new FinnhubMessage.Error("Too many requests").isSymbolLimit());
        assertFalse(new FinnhubMessage.Error(null).isSymbolLimit());
    }

    @Test
    void malformedMessagesNeverThrow() {
        for (String text : new String[] {null, "", "   ", "not json", "{", "[]", "42", "{\"data\":[]}",
                "{\"type\":7}", "{\"type\":\"trade\"}", "{\"type\":\"trade\",\"data\":{}}"}) {
            assertInstanceOf(FinnhubMessage.Malformed.class, parser.parse(text), String.valueOf(text));
        }
        assertEquals(new FinnhubMessage.Error(""), parser.parse("{\"type\":\"error\"}"));
    }

    @Test
    void readsARestQuoteAndTreatsZerosAsNoQuote() {
        FinnhubMessageParser.RestQuote quote = parser.parseQuote(
                "{\"c\":234.12,\"d\":1.2,\"dp\":0.5,\"h\":235,\"l\":230,\"o\":231,\"pc\":232.92,\"t\":1765990800}").orElseThrow();
        assertEquals(new BigDecimal("234.12"), quote.price());
        assertEquals(Instant.ofEpochSecond(1765990800L), quote.at());

        assertTrue(parser.parseQuote("{\"c\":0,\"d\":null,\"dp\":null,\"h\":0,\"l\":0,\"o\":0,\"pc\":0,\"t\":0}").isEmpty());
        assertTrue(parser.parseQuote("{\"error\":\"You don't have access to this resource.\"}").isEmpty());
        assertTrue(parser.parseQuote("<html>").isEmpty());
        assertTrue(parser.parseQuote("{\"c\":12.5,\"t\":\"soon\"}").isEmpty());
    }

    @Test
    void writesSubscribeRequestsInTheDocumentedShape() {
        assertEquals("{\"type\":\"subscribe\",\"symbol\":\"AAPL\"}", FinnhubMessageParser.subscription(true, "AAPL"));
        assertEquals("{\"type\":\"unsubscribe\",\"symbol\":\"BRK.B\"}", FinnhubMessageParser.subscription(false, "BRK.B"));
    }

    @Test
    void symbolsKeepTheDotByDefaultAndCanUseAnotherSeparator() {
        assertEquals("BRK.B", new FinnhubSymbols(".").toFinnhub("BRK.B"));
        assertEquals("BRK.B", new FinnhubSymbols(null).toFinnhub("BRK.B"));
        assertEquals("BF-B", new FinnhubSymbols("-").toFinnhub("BF.B"));
        assertEquals("AAPL", new FinnhubSymbols("-").toFinnhub("AAPL"));
    }
}
