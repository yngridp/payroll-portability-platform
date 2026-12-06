CREATE TABLE beneficiary_authorization (
    id                       UUID PRIMARY KEY,
    beneficiary_id           VARCHAR(50)              NOT NULL,
    central_authorization_id VARCHAR(100)             NOT NULL,
    created_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_beneficiary_authorization_beneficiary UNIQUE (beneficiary_id)
);
