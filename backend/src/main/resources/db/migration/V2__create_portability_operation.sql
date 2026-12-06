CREATE TABLE portability_operation (
    id                         UUID PRIMARY KEY,
    idempotency_key            VARCHAR(100)             NOT NULL,
    request_fingerprint        VARCHAR(64)              NOT NULL,
    beneficiary_id             VARCHAR(50)              NOT NULL,
    destination_bank_code      VARCHAR(3)               NOT NULL,
    destination_branch         VARCHAR(5)               NOT NULL,
    destination_account_number VARCHAR(20)              NOT NULL,
    protocol                   VARCHAR(100),
    status                     VARCHAR(20)              NOT NULL,
    failure_reason             VARCHAR(500),
    created_at                 TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                 TIMESTAMP WITH TIME ZONE NOT NULL,
    -- One operation per client intent: retries with the same key can never create a second row.
    CONSTRAINT uk_portability_operation_idempotency_key UNIQUE (idempotency_key)
);

CREATE INDEX idx_portability_operation_beneficiary_status ON portability_operation (beneficiary_id, status);

-- Snapshot of the installments as returned by the Central when the operation was requested.
CREATE TABLE portability_operation_installment (
    operation_id   UUID           NOT NULL REFERENCES portability_operation (id),
    installment_id VARCHAR(50)    NOT NULL,
    agreement_id   VARCHAR(50)    NOT NULL,
    amount         NUMERIC(12, 2) NOT NULL,
    discount_date  DATE           NOT NULL,
    PRIMARY KEY (operation_id, installment_id)
);
