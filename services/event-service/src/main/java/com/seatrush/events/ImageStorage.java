package com.seatrush.events;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

import java.net.URI;

@Component
@EnableConfigurationProperties(ImageStorage.Settings.class)
class ImageStorage {

    @ConfigurationProperties("seatrush.storage")
    record Settings(String bucket, String region, String endpoint) {}

    record Image(byte[] bytes, String contentType) {}

    private final S3Client s3;
    private final String bucket;
    private final boolean local;

    ImageStorage(Settings settings) {
        this.bucket = settings.bucket();
        this.local = StringUtils.hasText(settings.endpoint());
        var builder = S3Client.builder().region(Region.of(settings.region()));
        if (local) {
            builder.endpointOverride(URI.create(settings.endpoint())).forcePathStyle(true)
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        }
        this.s3 = builder.build();
    }

    void store(String key, byte[] bytes, String contentType) {
        try {
            put(key, bytes, contentType);
        } catch (NoSuchBucketException e) {
            if (!local) {
                throw e; // In AWS the bucket belongs to Terraform.
            }
            s3.createBucket(b -> b.bucket(bucket));
            put(key, bytes, contentType);
        }
    }

    Image load(String key) {
        var object = s3.getObjectAsBytes(b -> b.bucket(bucket).key(key));
        return new Image(object.asByteArray(), object.response().contentType());
    }

    private void put(String key, byte[] bytes, String contentType) {
        s3.putObject(b -> b.bucket(bucket).key(key).contentType(contentType), RequestBody.fromBytes(bytes));
    }
}
