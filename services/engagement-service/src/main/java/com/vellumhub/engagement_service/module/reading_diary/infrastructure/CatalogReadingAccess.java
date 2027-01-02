package com.vellumhub.engagement_service.module.reading_diary.infrastructure;

import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingAccess;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import java.util.Arrays;
import java.util.List;

@Component
public class CatalogReadingAccess implements ReadingAccess {
    private final RestClient catalog;

    public CatalogReadingAccess(@Value("${app.reading-diary.catalog-url:http://catalog-service:8080}") String url) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        catalog = RestClient.builder().requestFactory(factory).baseUrl(url).build();
    }

    @Override
    public int pageCount(UUID readingId, String accessToken) {
        var book = get("/book-progress/readings/{readingId}/book", readingId, accessToken, ReadingBook.class);
        return book.pageCount();
    }

    @Override
    public List<UUID> history(UUID bookId, String accessToken) {
        var readings = get("/book-progress/{bookId}/readings", bookId, accessToken, ReadingRef[].class);
        return Arrays.stream(readings).map(ReadingRef::id).toList();
    }

    private <T> T get(String path, UUID id, String token, Class<T> type) {
        try {
            var body = catalog.get().uri(path, id)
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve()
                    .body(type);
            if (body == null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Empty catalog response");
            }
            return body;
        } catch (RestClientResponseException response) {
            throw switch (response.getStatusCode().value()) {
                case 404 -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reading not found");
                case 403 -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Catalog reading scope required");
                default -> unavailable();
            };
        } catch (RestClientException failure) {
            throw unavailable();
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Catalog is unavailable");
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record ReadingRef(UUID id) {}
    private record ReadingBook(int pageCount) {}
}
