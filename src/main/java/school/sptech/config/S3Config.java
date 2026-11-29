package school.sptech.config;

import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

public class S3Config {
    private final S3Client s3Client;

    public S3Config() {
        String awsRegion = System.getenv("AWS_REGION");
        Region region = (awsRegion != null && !awsRegion.isBlank())
                ? Region.of(awsRegion)
                : Region.US_EAST_1;

        this.s3Client = S3Client.builder()
                .region(region)
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    public S3Client getS3Client() {
        return s3Client;
    }
}
