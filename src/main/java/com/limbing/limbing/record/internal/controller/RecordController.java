package com.limbing.limbing.record.internal.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.limbing.limbing.record.internal.dto.ConfirmUploadResponse;
import com.limbing.limbing.record.internal.dto.RecordBatchCreateRequest;
import com.limbing.limbing.record.internal.dto.RecordBatchCreateResponse;
import com.limbing.limbing.record.internal.dto.UploadUrlRequest;
import com.limbing.limbing.record.internal.dto.UploadUrlResponse;
import com.limbing.limbing.record.internal.service.RecordBatchCreateService;
import com.limbing.limbing.record.internal.service.RecordConfirmFacadeService;
import com.limbing.limbing.record.internal.service.RecordRegistrationService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] Record REST API 컨트롤러.
 *
 */
@RestController
@RequestMapping("/api/v1/records")
@RequiredArgsConstructor
class RecordController implements RecordControllerDocs {

    private final RecordRegistrationService recordRegistrationService;
    private final RecordBatchCreateService recordBatchCreateService;
    private final RecordConfirmFacadeService recordConfirmFacadeService;

    /**
     * RECORD-001 : 운동 세션 단위 기록 일괄 등록.
     *
     * 같은 idempotencyKey 로 재요청하면 최초 생성분을 그대로 반환하며, 아직 업로드하지 않은 기록에 한해
     * Presigned URL 을 다시 서명해 내려준다.
     */
    @PostMapping("/batches")
    @ResponseStatus(HttpStatus.CREATED)
    public RecordBatchCreateResponse createBatch(
            @AuthenticationPrincipal(expression = "userId") Long userId,
            @Valid @RequestBody RecordBatchCreateRequest request
    ) {
        return recordBatchCreateService.createBatch(userId, request);
    }

    /**
     * RECORD-001 : 1차 등록 + Presigned URL 발급.
     *
     * 로그인한 사용자만 호출 가능하다. 인증 주체(AuthenticatedUser)에서 userId 를 주입받는다.
     *
     * @deprecated 배치 등록({@link #createBatch})으로 일원화한다. 시도 횟수를 받지 못해 1 로 고정된다.
     */
    @Deprecated(forRemoval = true)
    @PostMapping("/upload-url")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadUrlResponse createPendingRecordWithUploadUrl(
            @AuthenticationPrincipal(expression = "userId") Long userId,
            @Valid @RequestBody UploadUrlRequest request
    ) {
        return recordRegistrationService.createPendingRecordWithUploadUrl(userId, request);
    }

    /**
     * RECORD-001 (2차) : 업로드 완료 확정.
     *
     * 클라이언트가 Presigned URL 로 S3 업로드를 마친 뒤 호출한다. 서버는 소유자/상태를 검증하고
     * 기록을 PROCESSING 으로 전이한다. 이미 확정된 기록이면 상태를 바꾸지 않고 현재 상태를 돌려준다.
     * 본인 기록만 확정할 수 있다
     */
    @PostMapping("/{recordId}/confirm")
    public ConfirmUploadResponse confirmUpload(
            @AuthenticationPrincipal(expression = "userId") Long userId,
            @PathVariable Long recordId
    ) {
        return recordConfirmFacadeService.confirmUpload(userId, recordId);
    }
}
