
package com.pulsehealth.medicalrecords.service;

import com.pulsehealth.medicalrecords.entity.AuditLog;

import org.springframework.stereotype.Service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AuditLogService {

    private final S3StorageService s3StorageService;
    private final JsonMapper jsonMapper;

    public AuditLogService(
            S3StorageService s3StorageService,
            JsonMapper jsonMapper) {
        this.s3StorageService = s3StorageService;
        this.jsonMapper = jsonMapper;
    }

    public void logActivity(
            String recordId,
            String patientId,
            String action,
            String performedBy) {

        AuditLog auditLog = new AuditLog();

        auditLog.setAuditId(UUID.randomUUID().toString());
        auditLog.setRecordId(recordId);
        auditLog.setPatientId(patientId);
        auditLog.setAction(action);
        auditLog.setPerformedBy(performedBy);
        auditLog.setTimestamp(Instant.now().toString());

        try {
            String json = jsonMapper.writeValueAsString(auditLog);

            String objectKey = "audit-logs/"
                    + patientId + "/"
                    + auditLog.getAuditId() + ".json";

            s3StorageService.uploadRecord(objectKey, json);

        } catch (JacksonException e) {
            throw new IllegalStateException(
                    "Failed to convert audit log to JSON", e);
        }
    }

    public List<AuditLog> getAuditLogs(String patientId) {

        String prefix = "audit-logs/";

        if (patientId != null && !patientId.isBlank()) {
            prefix = prefix + patientId + "/";
        }

        List<String> jsonRecords =
                s3StorageService.downloadRecords(prefix);

        return jsonRecords.stream()
                .map(json -> jsonMapper.readValue(json, AuditLog.class))
                .toList();
    }
}
