package com.fooddelivery.gateway.config;

import org.junit.jupiter.api.Test;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests {@link ServiceDnsConfig} by applying its customizer to a plain {@link HttpClient} and reading the resolver
 * settings of the result; no DNS server is involved.
 */
class ServiceDnsConfigTest {

    @Test
    void customizedClientKeepsALookedUpAddressAtMostTheConfiguredTime() {
        HttpClient client = new ServiceDnsConfig().serviceDnsCustomizer(Duration.ofSeconds(10))
                .customize(HttpClient.create());

        assertThat(client.configuration().getNameResolverProvider().cacheMaxTimeToLive())
                .isEqualTo(Duration.ofSeconds(10));
    }
}
