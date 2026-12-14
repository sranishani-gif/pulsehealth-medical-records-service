
package com.pulsehealth.medicalrecords.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ArchiveRecordRequest(

        @NotBlank(message = "Patient ID is required")
        String patientId,

        @NotBlank(message = "Record type is required")
        @Pattern(
                regexp = "(?i)telemetry|anomaly|alert",
                message = "Record type must be telemetry, anomaly, or alert"
        )
        String recordType,

        @NotBlank(message = "Medical record JSON content is required")
        String jsonContent,

        @NotBlank(message = "Performed by is required")
        String performedBy

) {
}
