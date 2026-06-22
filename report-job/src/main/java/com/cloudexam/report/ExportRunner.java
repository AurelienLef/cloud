package com.cloudexam.report;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.time.LocalDate;
import java.util.*;

@Component
public class ExportRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ExportRunner.class);

    @Value("${aws.region}")        private String region;
    @Value("${aws.bookings-table}") private String table;
    @Value("${aws.reports-bucket}") private String bucket;

    @Override
    public void run(String... args) throws Exception {
        log.info("Demarrage de l'export des reservations. Table={}, Bucket={}", table, bucket);

        DynamoDbClient db = DynamoDbClient.builder().region(Region.of(region)).build();
        S3Client s3 = S3Client.builder().region(Region.of(region)).build();

        List<Map<String, Object>> bookings = new ArrayList<>();
        Map<String, AttributeValue> lastKey = null;
        do {
            ScanRequest.Builder rb = ScanRequest.builder().tableName(table);
            if (lastKey != null && !lastKey.isEmpty()) rb.exclusiveStartKey(lastKey);
            ScanResponse resp = db.scan(rb.build());
            for (Map<String, AttributeValue> item : resp.items()) {
                bookings.add(flatten(item));
            }
            lastKey = resp.lastEvaluatedKey();
        } while (lastKey != null && !lastKey.isEmpty());

        log.info("{} reservations recuperees.", bookings.size());

        Map<String, Object> export = new LinkedHashMap<>();
        export.put("generatedAt", java.time.Instant.now().toString());
        export.put("count", bookings.size());
        export.put("bookings", bookings);
        String json = new ObjectMapper().writerWithDefaultPrettyPrinter()
                .writeValueAsString(export);

        String day = LocalDate.now().toString();
        String key = "bookings/" + day + "/bookings-export.json";
        s3.putObject(PutObjectRequest.builder()
                        .bucket(bucket).key(key).contentType("application/json").build(),
                RequestBody.fromString(json));

        log.info("Export ecrit dans s3://{}/{}", bucket, key);
        db.close();
        s3.close();
    }

    private Map<String, Object> flatten(Map<String, AttributeValue> item) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (var e : item.entrySet()) {
            AttributeValue v = e.getValue();
            if (v.s() != null)      m.put(e.getKey(), v.s());
            else if (v.n() != null) m.put(e.getKey(), v.n());
            else                    m.put(e.getKey(), v.toString());
        }
        return m;
    }
}
