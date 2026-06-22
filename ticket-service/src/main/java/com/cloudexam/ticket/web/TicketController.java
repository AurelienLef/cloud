package com.cloudexam.ticket.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;
    private final long ttlMinutes;

    public TicketController(S3Client s3, S3Presigner presigner, @Value("${aws.tickets-bucket}") String bucket, @Value("${aws.url-ttl-minutes}") long ttlMinutes) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = bucket;
        this.ttlMinutes = ttlMinutes;
    }

    @PostMapping
    public Map<String, String> generate(@RequestBody Map<String, Object> req) {
        String bookingId = String.valueOf(req.get("bookingId"));
        String content = """
                ----- BILLET CLOUD-EXAM -----
                Reference reservation : %s
                Titulaire             : %s
                Evenement             : %s
                Lieu                  : %s
                Date                  : %s
                Nombre de places      : %s
                Montant total         : %s EUR
                ----------------------------
                """.formatted(
                bookingId,
                req.get("customerName"),
                req.get("eventName"),
                req.get("venue"),
                req.get("date"),
                req.get("quantity"),
                req.get("amount"));

        String key = "tickets/" + bookingId + ".txt";
        s3.putObject(PutObjectRequest.builder()
                        .bucket(bucket).key(key).contentType("text/plain").build(),
                software.amazon.awssdk.core.sync.RequestBody.fromString(content));

        return Map.of("ticketKey", key, "downloadUrl", presign(key));
    }

    @GetMapping("/{bookingId}/url")
    public Map<String, String> refreshUrl(@PathVariable String bookingId) {
        String key = "tickets/" + bookingId + ".txt";
        return Map.of("ticketKey", key, "downloadUrl", presign(key));
    }

    private String presign(String key) {
        GetObjectRequest get = GetObjectRequest.builder().bucket(bucket).key(key).build();
        GetObjectPresignRequest presignReq = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(ttlMinutes))
                .getObjectRequest(get)
                .build();
        return presigner.presignGetObject(presignReq).url().toString();
    }
}
