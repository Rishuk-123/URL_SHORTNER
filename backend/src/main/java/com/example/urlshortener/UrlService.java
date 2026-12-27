package com.example.urlshortener;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
public class UrlService {

    private static final String CACHE_PREFIX = "url:";

    @PersistenceContext
    private EntityManager entityManager;

    private final ShortCodeGenerator generator;
    private final StringRedisTemplate redisTemplate;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    @Value("${app.kafka.click-topic:url.clicked}")
    private String clickTopic;

    public UrlService(ShortCodeGenerator generator,
                      StringRedisTemplate redisTemplate,
                      KafkaTemplate<String, String> kafkaTemplate) {
        this.generator = generator;
        this.redisTemplate = redisTemplate;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Transactional
    public String createShortUrl(String rawUrl) {
        String normalizedUrl = validateAndNormalize(rawUrl);
        String code = uniqueShortCode();

        UrlMapping mapping = new UrlMapping(code, normalizedUrl, Instant.now());
        entityManager.persist(mapping);
        entityManager.flush();

        redisTemplate.opsForValue().set(CACHE_PREFIX + code, normalizedUrl, Duration.ofHours(24));
        return baseUrl + "/" + code;
    }

    public Optional<String> getOriginalUrl(String shortCode) {
        String cacheKey = CACHE_PREFIX + shortCode;
        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            publishClickEvent(shortCode);
            return Optional.of(cached);
        }

        Optional<UrlMapping> fromDb = entityManager
                .createQuery("SELECT u FROM UrlMapping u WHERE u.shortCode = :code", UrlMapping.class)
                .setParameter("code", shortCode)
                .getResultStream()
                .findFirst();

        if (fromDb.isEmpty()) {
            return Optional.empty();
        }

        String originalUrl = fromDb.get().getOriginalUrl();
        redisTemplate.opsForValue().set(cacheKey, originalUrl, Duration.ofHours(24));
        publishClickEvent(shortCode);
        return Optional.of(originalUrl);
    }

    private void publishClickEvent(String shortCode) {
        String payload = String.format("{\"shortCode\":\"%s\",\"clickedAt\":\"%s\"}", shortCode, Instant.now());
        kafkaTemplate.send(clickTopic, shortCode, payload);
    }

    private String uniqueShortCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            String candidate = generator.generateCode();
            Long count = entityManager
                    .createQuery("SELECT COUNT(u) FROM UrlMapping u WHERE u.shortCode = :code", Long.class)
                    .setParameter("code", candidate)
                    .getSingleResult();
            if (count == 0) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique short code");
    }

    private String validateAndNormalize(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("URL must not be blank");
        }
        URI uri = URI.create(rawUrl.trim());
        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new IllegalArgumentException("URL must start with http:// or https://");
        }
        return uri.toString();
    }
}
