package com.payroll.portability.operation;

import java.util.UUID;

public class OperationNotFoundException extends RuntimeException {

    public OperationNotFoundException(UUID id) {
        super("Portability operation " + id + " was not found");
    }
}
