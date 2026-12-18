package com.alphadraft.skeleton.research;

import java.security.Principal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Rewriting a company's description, or going back to the original. Admins only, like everything
// under /admin (SecurityConfig).
@RestController
@RequestMapping("/admin/stocks/{ticker}/blurb")
public class AdminBlurbController {

    public record BlurbBody(String blurb) {
    }

    private final StockProfileService profiles;

    public AdminBlurbController(StockProfileService profiles) {
        this.profiles = profiles;
    }

    @PutMapping
    public StockProfileService.Profile rewrite(@PathVariable String ticker, @RequestBody BlurbBody body, Principal principal) {
        return profiles.overrideBlurb(ticker, body.blurb(), principal.getName());
    }

    @DeleteMapping
    public StockProfileService.Profile restore(@PathVariable String ticker) {
        return profiles.restoreBlurb(ticker);
    }
}
