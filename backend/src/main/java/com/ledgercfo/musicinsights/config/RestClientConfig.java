package com.ledgercfo.musicinsights.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

/**
 * Dedicated {@link RestClient} per upstream, each with its own timeouts.
 *
 * <p>They differ by an order of magnitude on purpose: iTunes is a fast lookup that should
 * fail quickly, whereas GLM-5.2 is a reasoning model and a cold request can legitimately
 * take the better part of a minute. Sharing one client would mean either cutting off the
 * LLM or letting a hung catalog call occupy a request thread for a minute.
 */
@Configuration
public class RestClientConfig {

    @Bean
    public RestClient itunesRestClient(RestClient.Builder builder, AppProperties properties,
                                       ObjectMapper objectMapper) {
        AppProperties.Itunes cfg = properties.itunes();

        /*
         * The iTunes Search API serves JSON but labels it `text/javascript;charset=utf-8`
         * - a leftover from its JSONP origins. The stock Jackson converter only claims
         * application/json, so without widening the supported types here every response
         * fails with "no suitable HttpMessageConverter found".
         */
        MappingJackson2HttpMessageConverter jsonConverter =
                new MappingJackson2HttpMessageConverter(objectMapper);
        jsonConverter.setSupportedMediaTypes(List.of(
                MediaType.APPLICATION_JSON,
                MediaType.valueOf("application/*+json"),
                MediaType.valueOf("text/javascript"),
                MediaType.valueOf("text/json"),
                MediaType.valueOf("text/plain")));

        return builder
                .baseUrl(cfg.baseUrl())
                .requestFactory(requestFactory(cfg.connectTimeoutMs(), cfg.readTimeoutMs()))
                .messageConverters(converters -> {
                    converters.removeIf(MappingJackson2HttpMessageConverter.class::isInstance);
                    converters.add(jsonConverter);
                })
                .build();
    }

    @Bean
    public RestClient aiRestClient(RestClient.Builder builder, AppProperties properties) {
        AppProperties.Ai cfg = properties.ai();
        return builder
                .baseUrl(cfg.baseUrl())
                .requestFactory(requestFactory(cfg.connectTimeoutMs(), cfg.readTimeoutMs()))
                .build();
    }

    private ClientHttpRequestFactory requestFactory(int connectTimeoutMs, int readTimeoutMs) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                // Apple redirects http -> https and between storefront hosts.
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        return factory;
    }
}
