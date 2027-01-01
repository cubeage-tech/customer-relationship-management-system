package com.company.crm.common.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;

/**
 * FR-1.5/ARC-7: documents in an S3 bucket, or a compatible service, used instead of the local disk
 * as soon as S3_BUCKET is set. Files stored on disk before that are still found: a key missing from
 * the bucket is looked up in {@link LocalDocumentStorage}. Copying the folder into the bucket with
 * the same keys completes the move.
 */
@Component
@Primary
@ConditionalOnExpression("!'${app.documents.s3.bucket:}'.isBlank()")
@Slf4j
public class S3DocumentStorage implements DocumentStorage {

    private final S3Client s3;
    private final String bucket;
    private final String encryption;
    private final LocalDocumentStorage local;

    @Autowired
    public S3DocumentStorage(@Value("${app.documents.s3.bucket}") String bucket,
                             @Value("${app.documents.s3.region}") String region,
                             @Value("${app.documents.s3.endpoint}") String endpoint,
                             @Value("${app.documents.s3.access-key}") String accessKey,
                             @Value("${app.documents.s3.secret-key}") String secretKey,
                             @Value("${app.documents.s3.encryption}") String encryption,
                             LocalDocumentStorage local) {
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(region.trim()))
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(5)).socketTimeout(Duration.ofSeconds(20)))
                .credentialsProvider(accessKey.isBlank() ? DefaultCredentialsProvider.create()
                        : StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey.trim(), secretKey.trim())))
                // Compatible services often don't know the newer checksum headers or signed chunks.
                .serviceConfiguration(S3Configuration.builder().chunkedEncodingEnabled(false).build())
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint.trim())).forcePathStyle(true);
        }
        this.s3 = builder.build();
        this.bucket = bucket.trim();
        this.encryption = encryption.isBlank() || "none".equalsIgnoreCase(encryption.trim()) ? null : encryption.trim();
        this.local = local;
        log.info("Documents are stored in bucket {}", this.bucket);
    }

    /** Written to a temporary file first: S3 needs the length, and a retry has to read the content again. */
    @Override
    public void store(String key, InputStream content) throws IOException {
        Path temp = Files.createTempFile("crm-upload-", ".tmp");
        try {
            Files.copy(content, temp, StandardCopyOption.REPLACE_EXISTING);
            PutObjectRequest.Builder request = PutObjectRequest.builder().bucket(bucket).key(key);
            if (encryption != null) {
                request.serverSideEncryption(encryption);
            }
            s3.putObject(request.build(), RequestBody.fromFile(temp));
        } catch (SdkException e) {
            throw new IOException("Could not store the document in the bucket", e);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    @Override
    public InputStream open(String key) throws IOException {
        try {
            return s3.getObject(r -> r.bucket(bucket).key(key));
        } catch (NoSuchKeyException e) {
            return local.open(key);
        } catch (SdkException e) {
            throw new IOException("Could not read the document from the bucket", e);
        }
    }

    /** Also removes a copy left on disk, so an erased document is really gone. */
    @Override
    public void delete(String key) throws IOException {
        try {
            s3.deleteObject(r -> r.bucket(bucket).key(key));
        } catch (SdkException e) {
            throw new IOException("Could not delete the document from the bucket", e);
        }
        local.delete(key);
    }

    @Override
    public String provider() {
        return "s3";
    }
}
