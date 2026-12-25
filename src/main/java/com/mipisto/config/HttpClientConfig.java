package com.mipisto.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Time limits for calls to Enable Banking. Without them a bank that accepts a request and never answers
 * would hold the sync (and every later one) forever.
 */
@Configuration
public class HttpClientConfig {

    @Bean
    RestClientCustomizer httpTimeouts(@Value("${enablebanking.connect-timeout:5s}") Duration connect,
                                      @Value("${enablebanking.read-timeout:30s}") Duration read) {
        HttpClientSettings settings = HttpClientSettings.defaults().withTimeouts(connect, read);
        return builder -> builder.requestFactory(ClientHttpRequestFactoryBuilder.detect().build(settings));
    }
}
