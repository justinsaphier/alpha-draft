package com.alphadraft.skeleton.dev;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

// The pieces that make the dev profile safe offline. The real price feed (TwelveDataClosingPriceProvider)
// and the real mailer (EmailNotifier) are switched off with @Profile("!dev"), so these are the only
// price provider and notifier there are: nothing in dev mode can call Twelve Data or send an email.
@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class DevConfig {

    // Static so it can run before this configuration (or anything else) is created.
    @Bean
    static DevDatabaseGuard devDatabaseGuard() {
        return new DevDatabaseGuard();
    }

    @Bean
    @Primary
    public DevClock devClock() {
        return new DevClock();
    }

    @Bean
    public DevLogNotifier devLogNotifier() {
        return new DevLogNotifier();
    }

    @Bean
    public FakeClosingPriceProvider fakeClosingPriceProvider(Clock clock) {
        return new FakeClosingPriceProvider(clock);
    }
}
