package com.example.payments.infrastructure.antifraud;

import com.example.payments.config.AntifraudProperties;
import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
public class AntifraudClientConfig {

    @Bean
    RestClient antifraudRestClient(AntifraudProperties antifraudProperties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(antifraudProperties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(antifraudProperties.readTimeout());
        return RestClient.builder()
                .baseUrl(antifraudProperties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
