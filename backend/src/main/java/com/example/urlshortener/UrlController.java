package com.example.urlshortener;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
public class UrlController {

    public record ShortenRequest(String url) {}
    public record ShortenResponse(String shortUrl) {}

    private final UrlService urlService;

    public UrlController(UrlService urlService) {
        this.urlService = urlService;
    }

    @PostMapping("/shorten")
    public ResponseEntity<?> shortenUrl(@RequestBody ShortenRequest request) {
        try {
            String shortUrl = urlService.createShortUrl(request.url());
            return ResponseEntity.status(HttpStatus.CREATED).body(new ShortenResponse(shortUrl));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @GetMapping("/{shortCode}")
    public ResponseEntity<Void> redirect(@PathVariable String shortCode) {
        return urlService.getOriginalUrl(shortCode)
                .map(target -> ResponseEntity.status(HttpStatus.FOUND)
                        .location(URI.create(target))
                        .<Void>build())
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
