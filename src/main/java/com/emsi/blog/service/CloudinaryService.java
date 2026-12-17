package com.emsi.blog.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Image storage on Cloudinary through its signed upload API.
 * Configured with one setting, CLOUDINARY_URL=cloudinary://API_KEY:API_SECRET@CLOUD_NAME
 * (the "API environment variable" shown on the Cloudinary dashboard).
 */
@Slf4j
@Service
public class CloudinaryService {

    private static final Pattern PUBLIC_ID = Pattern.compile("/image/upload/(?:v\\d+/)?(.+?)(?:\\.[a-zA-Z0-9]+)?$");

    private final WebClient webClient;
    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final String uploadPreset;

    public CloudinaryService(WebClient.Builder builder,
                             @Value("${cloudinary.url:${CLOUDINARY_URL:}}") String cloudinaryUrl,
                             @Value("${cloudinary.api-secret:${CLOUDINARY_API_SECRET:}}") String separateSecret,
                             @Value("${cloudinary.cloud-name:${CLOUDINARY_CLOUD_NAME:}}") String cloudNameSetting,
                             @Value("${cloudinary.upload-preset:${CLOUDINARY_UPLOAD_PRESET:}}") String uploadPreset) {
        this.webClient = builder.build();
        String name = null, key = null, secret = null;
        if (cloudinaryUrl != null && !cloudinaryUrl.isBlank()) {
            try {
                // Accept the dashboard's line as-is, with or without the "CLOUDINARY_URL=" prefix or quotes.
                String value = cloudinaryUrl.trim().replaceFirst("^CLOUDINARY_URL=", "").replace("\"", "").replace("'", "").trim();
                URI uri = URI.create(value);
                String[] creds = uri.getUserInfo().split(":", 2);
                key = creds[0];
                secret = creds[1];
                name = uri.getHost();
                // The dashboard copies the URL with the secret masked as "*****": take it from its own setting then.
                if (separateSecret != null && !separateSecret.isBlank()) {
                    secret = separateSecret.trim();
                }
                if (secret.isBlank() || secret.contains("*")) {
                    log.error("CLOUDINARY_URL has no usable API secret: set CLOUDINARY_API_SECRET");
                    secret = null;
                }
            } catch (Exception e) {
                log.error("CLOUDINARY_URL is not in the form cloudinary://API_KEY:API_SECRET@CLOUD_NAME");
            }
        }
        if (name == null && cloudNameSetting != null && !cloudNameSetting.isBlank()) {
            name = cloudNameSetting.trim();
        }
        this.uploadPreset = uploadPreset == null || uploadPreset.isBlank() ? null : uploadPreset.trim();
        this.cloudName = name;
        this.apiKey = key;
        this.apiSecret = secret;
        if (isEnabled()) {
            log.info("Image uploads go to Cloudinary (cloud '{}', {})", cloudName,
                    isSigned() ? "signed" : "unsigned preset '" + this.uploadPreset + "'");
        }
    }

    /** Signed mode (API key + secret) or unsigned mode (cloud name + unsigned upload preset). */
    public boolean isEnabled() {
        return cloudName != null && (isSigned() || uploadPreset != null);
    }

    private boolean isSigned() {
        return apiKey != null && apiSecret != null;
    }

    /** Uploads an image into the given folder and returns its public HTTPS URL. */
    @SuppressWarnings("unchecked")
    public String upload(MultipartFile file, String folder) throws IOException {
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000);
        Map<String, String> params = new TreeMap<>();
        params.put("folder", folder);
        params.put("timestamp", timestamp);

        MultipartBodyBuilder body = new MultipartBodyBuilder();
        String filename = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        body.part("file", new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        if (isSigned()) {
            params.forEach(body::part);
            body.part("api_key", apiKey);
            body.part("signature", sign(params));
        } else {
            body.part("upload_preset", uploadPreset);
            body.part("folder", folder);
        }

        Map<String, Object> response = webClient.post()
                .uri("https://api.cloudinary.com/v1_1/{cloud}/image/upload", cloudName)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(body.build()))
                .retrieve()
                .bodyToMono(Map.class)
                .block();
        if (response == null || response.get("secure_url") == null) {
            throw new IOException("Cloudinary did not return a URL");
        }
        return (String) response.get("secure_url");
    }

    /** Deletes an image given the URL returned by {@link #upload}. */
    public void deleteByUrl(String url) {
        String publicId = publicIdFromUrl(url);
        if (publicId == null) {
            return;
        }
        if (!isSigned()) {
            // Deleting needs the API secret; in unsigned mode the image simply stays in the media library.
            log.info("Not deleting {} from Cloudinary: no API secret configured", publicId);
            return;
        }
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000);
        Map<String, String> params = new TreeMap<>();
        params.put("public_id", publicId);
        params.put("timestamp", timestamp);

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        params.forEach(form::add);
        form.add("api_key", apiKey);
        form.add("signature", sign(params));

        webClient.post()
                .uri("https://api.cloudinary.com/v1_1/{cloud}/image/destroy", cloudName)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(form))
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    /** "https://res.cloudinary.com/c/image/upload/v12/blog/users/5/x.png" -> "blog/users/5/x" */
    public String publicIdFromUrl(String url) {
        if (url == null || cloudName == null || !url.contains("res.cloudinary.com/" + cloudName + "/")) {
            return null;
        }
        Matcher m = PUBLIC_ID.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    // Cloudinary signature: SHA-1 of the sorted "k=v&k=v" params followed by the API secret.
    private String sign(Map<String, String> sortedParams) {
        StringBuilder toSign = new StringBuilder();
        sortedParams.forEach((k, v) -> {
            if (toSign.length() > 0) toSign.append('&');
            toSign.append(k).append('=').append(v);
        });
        toSign.append(apiSecret);
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            return HexFormat.of().formatHex(sha1.digest(toSign.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
