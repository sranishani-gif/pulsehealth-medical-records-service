
package com.pulsehealth.medicalrecords.controller;

import com.pulsehealth.medicalrecords.dto.ArchiveRecordRequest;
import com.pulsehealth.medicalrecords.entity.AuditLog;
import com.pulsehealth.medicalrecords.entity.MedicalRecord;
import com.pulsehealth.medicalrecords.service.AuditLogService;
import com.pulsehealth.medicalrecords.service.MedicalRecordService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/medical-records")
public class MedicalRecordController {

    private final MedicalRecordService medicalRecordService;
    private final AuditLogService auditLogService;

    public MedicalRecordController(
            MedicalRecordService medicalRecordService,
            AuditLogService auditLogService) {
        this.medicalRecordService = medicalRecordService;
        this.auditLogService = auditLogService;
    }

    @PostMapping("/archive")
    public ResponseEntity<MedicalRecord> archiveRecord(
            @Valid @RequestBody ArchiveRecordRequest request) {

        MedicalRecord record = medicalRecordService.archiveRecord(
                request.patientId(),
                request.recordType(),
                request.jsonContent(),
                request.performedBy());

        return ResponseEntity.status(HttpStatus.CREATED).body(record);
    }

    // Receives the complete anomaly JSON from the anomaly service.
    @PostMapping(
            value = "/anomalies/archive",
            consumes = "application/json")
    public ResponseEntity<MedicalRecord> archiveAnomaly(
            @RequestBody String anomalyJson,
            @RequestHeader(
                    value = "X-Performed-By",
                    defaultValue = "anomaly-service")
            String performedBy) {

        MedicalRecord record =
                medicalRecordService.archiveAnomaly(
                        anomalyJson, performedBy);

        return ResponseEntity.ok(record);
    }

    @GetMapping("/{recordId}")
    public ResponseEntity<MedicalRecord> getRecord(
            @PathVariable String recordId) {

        MedicalRecord record =
                medicalRecordService.getRecord(recordId);

        if (record == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(record);
    }

    @GetMapping("/{recordId}/download")
    public ResponseEntity<String> downloadRecord(
            @PathVariable String recordId) {

        String content =
                medicalRecordService.downloadRecord(recordId);

        return ResponseEntity.ok()
                .header("Content-Type", "application/json")
                .body(content);
    }

    @GetMapping("/patients/{patientId}")
    public ResponseEntity<List<MedicalRecord>> getPatientRecords(
            @PathVariable String patientId) {

        return ResponseEntity.ok(
                medicalRecordService.getPatientRecords(patientId));
    }

    @GetMapping("/patients/{patientId}/export")
    public ResponseEntity<List<Map<String, String>>> exportPatientRecords(
            @PathVariable String patientId) {

        return ResponseEntity.ok(
                medicalRecordService.exportPatientRecords(patientId));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<List<AuditLog>> getAuditLogs(
            @RequestParam(required = false) String patientId) {

        return ResponseEntity.ok(
                auditLogService.getAuditLogs(patientId));
    }

    @GetMapping("/retention/status")
    public ResponseEntity<List<MedicalRecord>> getRetentionStatus() {

        return ResponseEntity.ok(
                medicalRecordService.getRetentionStatus());
    }
}
