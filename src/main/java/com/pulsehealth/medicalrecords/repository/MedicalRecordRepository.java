
package com.pulsehealth.medicalrecords.repository;

import com.pulsehealth.medicalrecords.entity.MedicalRecord;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

import java.util.List;

@Repository
public class MedicalRecordRepository {

    private final DynamoDbTable<MedicalRecord> medicalRecordTable;

    public MedicalRecordRepository(
            DynamoDbClient dynamoDbClient,
            @Value("${aws.dynamodb.table-name}") String tableName) {

        DynamoDbEnhancedClient enhancedClient =
                DynamoDbEnhancedClient.builder()
                        .dynamoDbClient(dynamoDbClient)
                        .build();

        this.medicalRecordTable = enhancedClient.table(
                tableName,
                TableSchema.fromBean(MedicalRecord.class)
        );
    }

    public void save(MedicalRecord record) {
        medicalRecordTable.putItem(record);
    }

    // Insert only if the record ID does not already exist.
    // Returns false if another record already uses this ID.
    public boolean saveIfNotExists(MedicalRecord record) {

        PutItemEnhancedRequest<MedicalRecord> request =
                PutItemEnhancedRequest.builder(MedicalRecord.class)
                        .item(record)
                        .conditionExpression(
                                Expression.builder()
                                        .expression(
                                                "attribute_not_exists(recordId)"
                                        )
                                        .build()
                        )
                        .build();

        try {
            medicalRecordTable.putItem(request);
            return true;

        } catch (ConditionalCheckFailedException e) {
            return false;
        }
    }

    public MedicalRecord findById(String recordId) {
        return medicalRecordTable.getItem(
                Key.builder()
                        .partitionValue(recordId)
                        .build()
        );
    }

    public List<MedicalRecord> findByPatientId(String patientId) {
        return medicalRecordTable.index("PatientIdIndex")
                .query(r -> r.queryConditional(
                        QueryConditional.keyEqualTo(
                                Key.builder()
                                        .partitionValue(patientId)
                                        .build()
                        )
                ))
                .stream()
                .flatMap(page -> page.items().stream())
                .toList();
    }

    public List<MedicalRecord> findAll() {
        return medicalRecordTable.scan()
                .stream()
                .flatMap(page -> page.items().stream())
                .toList();
    }
}
