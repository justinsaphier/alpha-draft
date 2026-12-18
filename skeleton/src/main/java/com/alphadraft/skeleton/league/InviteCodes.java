package com.alphadraft.skeleton.league;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

// Makes the codes in invite links: 8 capital letters and digits, with no look-alikes (0 and O, 1, I
// and L), so a code can be read out loud or typed from a screenshot.
@Component
public class InviteCodes {

    static final int LENGTH = 8;
    static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    private final SecureRandom random = new SecureRandom();
    private final LeagueRepository leagues;

    public InviteCodes(LeagueRepository leagues) {
        this.leagues = leagues;
    }

    // A code no league is using.
    public String next() {
        while (true) {
            StringBuilder code = new StringBuilder(LENGTH);
            for (int i = 0; i < LENGTH; i++) {
                code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            if (!leagues.existsByInviteCode(code.toString())) {
                return code.toString();
            }
        }
    }

    // What someone typed, as codes are stored: capitals, without the spaces or dashes they may have added.
    public static String normalize(String typed) {
        return typed == null ? "" : typed.replaceAll("[\\s-]", "").toUpperCase();
    }

    // Gives every league that has no code one. Returns how many there were; a second run finds none.
    public int backfill() {
        int filled = 0;
        for (League league : leagues.findAll()) {
            if (league.getInviteCode() == null) {
                league.setInviteCode(next());
                leagues.save(league);
                filled++;
            }
        }
        return filled;
    }
}
