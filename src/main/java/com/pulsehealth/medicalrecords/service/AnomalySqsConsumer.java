
package com.pulsehealth.medicalrecords.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;

@Service
public class AnomalySqsConsumer {

    private static final Logger logger =
            LoggerFactory.getLogger(AnomalySqsConsumer.class);

    private final SqsClient sqsClient;
    private final MedicalRecordService medicalRecordService;
    private final String queueUrl;
    private final boolean enabled;

    public AnomalySqsConsumer(
            SqsClient sqsClient,
            MedicalRecordService medicalRecordService,
            @Value("${aws.sqs.queue-url:}") String queueUrl,
            @Value("${aws.sqs.enabled:false}") boolean enabled) {

        this.sqsClient = sqsClient;
        this.medicalRecordService = medicalRecordService;
        this.queueUrl = queueUrl;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${aws.sqs.poll-interval-ms:5000}")
    public void receiveAnomalyMessages() {

        if (!enabled || queueUrl == null || queueUrl.isBlank()) {
            return;
        }

        try {
            ReceiveMessageRequest request =
                    ReceiveMessageRequest.builder()
                            .queueUrl(queueUrl)
                            .maxNumberOfMessages(10)
                            .waitTimeSeconds(10)
                            .visibilityTimeout(60)
                            .build();

            var response = sqsClient.receiveMessage(request);

            for (Message message : response.messages()) {
                processMessage(message);
            }

        } catch (Exception e) {
            logger.error("Failed to receive anomaly messages from SQS", e);
        }
    }

    private void processMessage(Message message) {

        try {
            logger.info("Received anomaly message from SQS");

            medicalRecordService.archiveAnomaly(
                    message.body(),
                    "anomaly-service"
            );

            DeleteMessageRequest deleteRequest =
                    DeleteMessageRequest.builder()
                            .queueUrl(queueUrl)
                            .receiptHandle(message.receiptHandle())
                            .build();

            sqsClient.deleteMessage(deleteRequest);

            logger.info("Anomaly archived successfully and SQS message deleted");

        } catch (Exception e) {
            logger.error(
                    "Failed to archive anomaly message. Message will remain in SQS for retry.",
                    e
            );
        }
    }
}
