package com.example.payments.support;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;

/**
 * Заглушки антифрода в WireMock через его REST API администрирования
 * ({@code /__admin}), без Java-библиотеки WireMock.
 */
public class AntifraudStub {

    private final RestClient adminClient;

    public AntifraudStub(GenericContainer<?> antifraudWireMock) {
        this.adminClient = RestClient.builder()
                .baseUrl(TestcontainersConfiguration.wireMockBaseUrl(antifraudWireMock) + "/__admin")
                .build();
    }

    public void reset() {
        adminClient.post().uri("/reset").retrieve().toBodilessEntity();
    }

    public void approve() {
        respondWith(200, "{\"decision\":\"APPROVED\"}", 0);
    }

    public void approveAfter(int delayMillis) {
        respondWith(200, "{\"decision\":\"APPROVED\"}", delayMillis);
    }

    public void reject() {
        respondWith(200, "{\"decision\":\"REJECTED\"}", 0);
    }

    public void failWithServerError() {
        respondWith(500, "{}", 0);
    }

    public void respondWithEmptyBody() {
        respondWith(200, "{}", 0);
    }

    /* Сколько раз сервис позвонил в антифрод */
    public int checkCallCount() {
        CountResponse countResponse = adminClient.post()
                .uri("/requests/count")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"method\":\"POST\",\"url\":\"/check\"}")
                .retrieve()
                .body(CountResponse.class);
        return countResponse.count();
    }

    private void respondWith(int status, String body, int delayMillis) {
        String mapping = """
                {
                  "request": {"method": "POST", "url": "/check"},
                  "response": {
                    "status": %d,
                    "headers": {"Content-Type": "application/json"},
                    "body": %s,
                    "fixedDelayMilliseconds": %d
                  }
                }
                """.formatted(status, quote(body), delayMillis);
        adminClient.post()
                .uri("/mappings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(mapping)
                .retrieve()
                .toBodilessEntity();
    }

    private static String quote(String json) {
        return "\"" + json.replace("\"", "\\\"") + "\"";
    }

    record CountResponse(int count) {
    }
}
