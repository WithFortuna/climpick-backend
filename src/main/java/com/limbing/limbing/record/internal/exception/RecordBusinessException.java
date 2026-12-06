package com.limbing.limbing.record.internal.exception;

import com.limbing.limbing.common.exception.BusinessException;

public class RecordBusinessException extends BusinessException {

    public RecordBusinessException(RecordErrorType errorType) {
        super(errorType);
    }

    public RecordBusinessException(RecordErrorType errorType, Throwable cause) {
        super(errorType, cause);
    }
}
