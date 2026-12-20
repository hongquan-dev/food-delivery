package com.fooddelivery.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

/**
 * Limits how long the gateway reuses the IP address it looked up for a service name, e.g. {@code auth} in Docker.
 *
 * <p>Reactor Netty keeps a resolved address as long as the DNS answer allows, which is 600 seconds with Docker's DNS.
 * {@code docker compose up -d --build} recreates a changed service with a new IP but keeps the gateway running, so
 * without this limit the gateway sends that service's requests to the old IP (500 "Connection refused", or another
 * container) for up to ten minutes.
 *
 * <p>The customizer applies to the gateway's {@link HttpClient} bean, which the HTTP routes, the WebSocket routes and
 * {@code JwksKeyProvider} all use.
 */
@Configuration
public class ServiceDnsConfig {

    // gateway.dns-cache-ttl: at most this long between two lookups of the same name (default 10s)
    @Bean
    public HttpClientCustomizer serviceDnsCustomizer(@Value("${gateway.dns-cache-ttl:10s}") Duration cacheTtl) {
        return client -> withDnsCacheTtl(client, cacheTtl);
    }

    // Copy of the client that keeps a looked-up address at most cacheTtl, whatever TTL the DNS server returns
    static HttpClient withDnsCacheTtl(HttpClient client, Duration cacheTtl) {
        return client.resolver(spec -> spec.cacheMaxTimeToLive(cacheTtl));
    }
}
