package com.alphadraft.skeleton.research;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

// The bundled file itself: nearly every starter stock has a blurb short enough for a card.
class BlurbDatasetTest {

    private final BlurbDataset dataset = new BlurbDataset();

    private static List<String> starterTickers() throws IOException {
        return new ClassPathResource("starter-stocks.txt").getContentAsString(StandardCharsets.UTF_8).lines()
                .filter(line -> !line.isBlank() && !line.startsWith("#")).map(line -> line.split("\\|")[0]).toList();
    }

    @Test
    void almostEveryStarterStockHasABlurb() throws IOException {
        List<String> missing = starterTickers().stream()
                .filter(ticker -> dataset.find(ticker).map(BlurbDataset.Entry::blurb).isEmpty()).toList();
        assertTrue(missing.size() <= 5, "no blurb for " + missing);
    }

    @Test
    void trickyTickersNameTheRightCompany() {
        assertTrue(dataset.find("AMZN").orElseThrow().blurb().startsWith("Amazon.com"));
        assertTrue(dataset.find("T").orElseThrow().blurb().startsWith("AT&T"));
        assertEquals("Berkshire Hathaway", dataset.find("BRK.B").orElseThrow().article());
        assertEquals("Alphabet Inc.", dataset.find("GOOG").orElseThrow().article());
    }

    @Test
    void blurbsAreShortPlainText() throws IOException {
        for (String ticker : starterTickers()) {
            dataset.find(ticker).map(BlurbDataset.Entry::blurb).ifPresent(blurb -> {
                assertTrue(blurb.length() <= 341 && blurb.length() > 30, ticker + ": " + blurb);
                assertFalse(blurb.contains("( ") || blurb.contains("{{") || blurb.contains("[["), ticker + ": " + blurb);
            });
        }
    }

    @Test
    void aMissingFileOnlyCostsTheBlurbs() {
        assertEquals(0, new BlurbDataset("no-such-file.json").size());
    }
}
