
package com.pulsehealth.medicalrecords.service;

import com.pulsehealth.medicalrecords.entity.MedicalRecord;
import com.pulsehealth.medicalrecords.repository.MedicalRecordRepository;

import org.springframework.stereotype.Service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.UUID;

@Service
public class MedicalRecordService {

    private final MedicalRecordRepository repository;
    private final S3StorageService s3StorageService;
    private final AuditLogService auditLogService;
    private final JsonMapper jsonMapper;

    public MedicalRecordService(
            MedicalRecordRepository repository,
            S3StorageService s3StorageService,
            AuditLogService auditLogService,
            JsonMapper jsonMapper) {

        this.repository = repository;
        this.s3StorageService = s3StorageService;
        this.auditLogService = auditLogService;
        this.jsonMapper = jsonMapper;
    }

    public MedicalRecord archiveRecord(
            String patientId,
            String recordType,
            String jsonContent,
            String performedBy) {

        String recordId = UUID.randomUUID().toString();
        String objectKey = getObjectKey(patientId, recordType, recordId);
        String checksum = calculateChecksum(jsonContent);

        MedicalRecord record = new MedicalRecord();
        record.setRecordId(recordId);
        record.setPatientId(patientId);
        record.setRecordType(recordType);
        record.setS3ObjectKey(objectKey);
        record.setCreatedAt(Instant.now().toString());
        record.setRetentionUntil(
                LocalDate.now().plusYears(7).toString());
        record.setChecksum(checksum);
        record.setArchiveStatus("PENDING");

        repository.save(record);
        s3StorageService.uploadRecord(objectKey, jsonContent);

        record.setArchiveStatus("ARCHIVED");
        repository.save(record);

        auditLogService.logActivity(
                recordId, patientId, "RECORD_ARCHIVED", performedBy);

        return record;
    }

    // Archive anomaly JSON using anomalyId to prevent duplicate records.
    public MedicalRecord archiveAnomaly(
            String jsonContent,
            String performedBy) {

        try {
            Map<?, ?> anomaly =
                    jsonMapper.readValue(jsonContent, Map.class);

            String anomalyId = String.valueOf(anomaly.get("anomalyId"));
            String patientId = String.valueOf(anomaly.get("patientId"));

            if (anomalyId.isBlank()
                    || "null".equals(anomalyId)
                    || patientId.isBlank()
                    || "null".equals(patientId)) {

                throw new IllegalArgumentException(
                        "Anomaly JSON must contain anomalyId and patientId");
            }

            // The same anomalyId always produces the same recordId.
            String recordId = UUID.nameUUIDFromBytes(
                    anomalyId.getBytes(StandardCharsets.UTF_8)
            ).toString();

            String objectKey =
                    getObjectKey(patientId, "anomaly", recordId);

            MedicalRecord record = new MedicalRecord();
            record.setRecordId(recordId);
            record.setAnomalyId(anomalyId);
            record.setPatientId(patientId);
            record.setRecordType("anomaly");
            record.setS3ObjectKey(objectKey);
            record.setCreatedAt(Instant.now().toString());
            record.setRetentionUntil(
                    LocalDate.now().plusYears(7).toString());
            record.setChecksum(calculateChecksum(jsonContent));
            record.setArchiveStatus("PENDING");

            // Try to insert only if this record ID does not exist.
            boolean inserted = repository.saveIfNotExists(record);

            if (!inserted) {

                record = repository.findById(recordId);

                if (record == null) {
                    throw new IllegalStateException(
                            "Could not retrieve existing anomaly record");
                }

                if (!anomalyId.equals(record.getAnomalyId())
                        || !patientId.equals(record.getPatientId())) {
                    throw new IllegalStateException(
                            "Anomaly ID conflicts with existing record");
                }

                // Already archived: do not upload or audit again.
                if ("ARCHIVED".equals(record.getArchiveStatus())) {
                    return record;
                }
            }

            // Upload the complete original JSON.
            s3StorageService.uploadRecord(objectKey, jsonContent);

            record.setArchiveStatus("ARCHIVED");
            repository.save(record);

            auditLogService.logActivity(
                    recordId,
                    patientId,
                    "ANOMALY_ARCHIVED",
                    performedBy);

            return record;

        } catch (JacksonException e) {
            throw new IllegalArgumentException(
                    "Invalid anomaly JSON", e);
        }
    }

    private String getObjectKey(
            String patientId, String recordType, String recordId) {

        String folder = switch (recordType.toLowerCase(Locale.ROOT)) {
            case "telemetry" -> "telemetry";
            case "anomaly" -> "anomalies";
            case "alert" -> "alerts";
            default -> throw new IllegalArgumentException(
                    "Invalid record type: " + recordType);
        };

        return folder + "/" + patientId + "/" + recordId + ".json";
    }

    private String calculateChecksum(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(
                    content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to calculate checksum", e);
        }
    }

    public MedicalRecord getRecord(String recordId) {
        return repository.findById(recordId);
    }

    public String downloadRecord(String recordId) {
        MedicalRecord record = repository.findById(recordId);

        if (record == null) {
            throw new IllegalArgumentException(
                    "Medical record not found: " + recordId);
        }

        return s3StorageService.downloadRecord(record.getS3ObjectKey());
    }

    public List<MedicalRecord> getPatientRecords(String patientId) {
        return repository.findByPatientId(patientId);
    }

    public List<Map<String, String>> exportPatientRecords(
            String patientId) {

        List<MedicalRecord> records =
                repository.findByPatientId(patientId);

        return records.stream()
                .map(record -> {
                    Map<String, String> exportedRecord =
                            new LinkedHashMap<>();

                    exportedRecord.put("recordId", record.getRecordId());
                    exportedRecord.put("recordType", record.getRecordType());
                    exportedRecord.put("createdAt", record.getCreatedAt());
                    exportedRecord.put(
                            "jsonContent",
                            s3StorageService.downloadRecord(
                                    record.getS3ObjectKey()));

                    return exportedRecord;
                })
                .toList();
    }

    public List<MedicalRecord> getRetentionStatus() {
        return repository.findAll();
    }
}
