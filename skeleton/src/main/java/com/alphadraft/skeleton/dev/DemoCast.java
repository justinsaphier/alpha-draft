package com.alphadraft.skeleton.dev;

import java.util.List;
import java.util.Map;

// The people in the dev demo. Everyone signs in with PASSWORD; emails end in @alphadraft.test, a domain
// that can never receive mail. Add a player here and use it in a DemoDataSeeder scenario.
public final class DemoCast {

    public static final String PASSWORD = "alphadraft";

    // What other players see of each demo player, and the team name they use in every league.
    public record Player(String email, String displayName, String teamName, String bio,
                         String credentials) {
    }

    public static final Player ALEX = new Player("alex@alphadraft.test", "Alex Rivera", "Buy the Dip",
            "Buys every dip. Some of them keep dipping.", "Software engineer, investing since 2015");
    public static final Player BLAKE = new Player("blake@alphadraft.test", "Blake Chen", "Blue Chip Ballers",
            "Only owns companies older than he is.", "CFA Level II candidate");
    public static final Player CASEY = new Player("casey@alphadraft.test", "Casey Morgan", "Hedge Hogs",
            "Quiet, patient and annoyingly right.", "Portfolio analyst, 6 years in equity research");
    public static final Player DANA = new Player("dana@alphadraft.test", "Dana Okafor", "Margin Callers",
            "Reads every earnings call transcript so you don't have to.", null);
    public static final Player EMERY = new Player("emery@alphadraft.test", "Emery Brooks", "Stonks Squad",
            "Here for the memes, staying for the trophies.", null);
    public static final Player FINLEY = new Player("finley@alphadraft.test", "Finley Park", "Contrarian Capital",
            "If everyone is long, I am short.", "Former options market maker");
    public static final Player GRAY = new Player("gray@alphadraft.test", "Gray Nakamura", "Theta Gang",
            "Sells premium, collects pennies, sleeps fine.", null);

    public static final List<Player> PLAYERS = List.of(ALEX, BLAKE, CASEY, DANA, EMERY, FINLEY, GRAY);

    public static final String ADMIN_NAME = "League Office";

    // Who the human drafters reach for first in each roster spot (see RosterSpots). Each player starts at
    // a different place in the list, so they do not all want the same stock.
    static final Map<Integer, List<String>> FAVOURITES = Map.of(
            1, List.of("NVDA", "MSFT", "AAPL", "AVGO", "ORCL", "AMD", "CRM", "ADBE"),
            2, List.of("JPM", "BRK.B", "V", "MA", "GS", "BAC", "MS", "PLD", "AMT", "EQIX", "SPGI", "O", "WFC"),
            3, List.of("LLY", "COST", "UNH", "JNJ", "PG", "WMT", "KO", "ABBV", "PEP", "MRK", "ISRG", "TMO"),
            4, List.of("XOM", "CVX", "LIN", "COP", "SHW", "FCX", "EOG", "NEM", "SLB", "ECL", "APD"),
            5, List.of("AMZN", "TSLA", "GE", "CAT", "HD", "UBER", "MCD", "BA", "NKE", "SBUX", "HON", "UNP"),
            6, List.of("GOOGL", "META", "NFLX", "NEE", "TMUS", "DIS", "SO", "DUK", "T", "VZ", "CMCSA"));

    private DemoCast() {
    }
}
