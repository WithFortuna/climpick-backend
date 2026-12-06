package com.limbing.limbing.record.internal.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.limbing.limbing.record.internal.dto.ConfirmUploadResponse;
import com.limbing.limbing.record.internal.dto.RecordBatchCreateRequest;
import com.limbing.limbing.record.internal.dto.RecordBatchCreateResponse;
import com.limbing.limbing.record.internal.dto.UploadUrlRequest;
import com.limbing.limbing.record.internal.dto.UploadUrlResponse;

@Tag(name = "Record", description = "기록(영상) API")
interface RecordControllerDocs {

    @Operation(summary = "운동 세션 단위 기록 일괄 등록",
            description = """
                    한 번의 운동에서 올린 기록 1~10건을 한 번에 등록한다. 운동 세션이 함께 만들어지고
                    영상이 있는 기록에는 S3 Presigned PUT URL(3600초 유효)이 발급된다.

                    - 영상(`video`)을 생략하면 후처리 파이프라인을 타지 않는 기록이 되어 곧바로 COMPLETED 다.
                      이 기록은 피드·검색은 물론 본인 프로필의 영상 목록에도 노출되지 않는다 —
                      영상 목록이 아닌 캘린더·통계에만 반영된다.
                    - `attemptCount` 는 그 문제에 붙은 횟수다. 
                    - 부분 실패는 없다. 하나라도 검증에 걸리면 배치 전체가 400 이며 message 에
                      `records[n].필드명` 으로 몇 번째 항목인지 담긴다.
                    - 업로드를 마친 뒤에는 기록마다 확정(confirm) API 를 호출해야 한다.

                    [멱등] 같은 `idempotencyKey` 로 재요청하면 세션을 새로 만들지 않고 최초 생성분을 반환한다.
                    Presigned URL 은 만료되므로 최초 응답을 그대로 돌려주지 않고 다시 서명한다. 이때
                    아직 올리지 않은 PENDING 기록에만 `upload` 가 담기고, 업로드를 마쳤거나(PROCESSING·COMPLETED)
                    후처리에 실패한(FAILED) 기록은 `null` 이다 — FAILED 는 영상 교체 API 로 복구한다.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "세션·기록 생성 및 업로드 URL 발급 성공"),
        @ApiResponse(responseCode = "400",
                description = "필수 값 누락·형식 오류, 미래 climbDate, content 500자 초과, 영상 있는 기록 11건 이상, "
                        + "배치 내 clientRecordId 중복, 미지원 확장자, 요청 gymId 와 다른 암장의 분류",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = {
                                @ExampleObject(name = "필수 값 누락(몇 번째 항목인지 포함)", value = """
                                        {"success": false, "code": "METHOD_ARGUMENT_NOT_VALID", "message": "records[1].gymHoldColorId: gymHoldColorId is required", "data": null}
                                        """),
                                @ExampleObject(name = "영상 11건 이상", value = """
                                        {"success": false, "code": "RECORD_BATCH_TOO_MANY_RECORDS", "message": "A batch can contain at most 10 videos", "data": null}
                                        """),
                                @ExampleObject(name = "미래 climbDate(사용자 기준 지역의 오늘 초과)", value = """
                                        {"success": false, "code": "RECORD_FUTURE_CLIMB_DATE_NOT_ALLOWED", "message": "climbDate must not be in the future", "data": null}
                                        """),
                                @ExampleObject(name = "clientRecordId 중복", value = """
                                        {"success": false, "code": "RECORD_BATCH_DUPLICATE_CLIENT_RECORD_ID", "message": "clientRecordId must be unique within a batch", "data": null}
                                        """),
                                @ExampleObject(name = "요청 gymId 와 다른 암장의 분류", value = """
                                        {"success": false, "code": "RECORD_GYM_MISMATCH", "message": "Record classification must belong to the requested gym", "data": null}
                                        """)
                        })),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """))),
        @ApiResponse(responseCode = "409",
                description = "같은 멱등키의 최초 요청이 아직 커밋되지 않았다. 잠시 뒤 재요청하면 최초 생성분을 받는다",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RECORD_BATCH_IN_PROGRESS", "message": "A batch with the same idempotency key is still being created", "data": null}
                                """)))
    })
    RecordBatchCreateResponse createBatch(
            @Parameter(hidden = true) Long userId,
            RecordBatchCreateRequest request
    );

    @Operation(summary = "[deprecated] 기록 1차 등록 + 업로드 URL 발급",
            deprecated = true,
            description = """
                    배치 등록(`POST /api/v1/records/batches`)으로 일원화한다. 이 API 는 시도 횟수를 받지 못해
                    `attemptCount` 가 1 로 고정되므로 완등률·플래시율 통계가 실제와 어긋난다.

                    2단계 업로드의 1차: PENDING 상태의 기록을 생성하고 S3 Presigned PUT URL(3600초 유효)을 발급한다.

                    - 문제는 (sectorId, gymDifficultyId(선택), gymHoldColorId) 조합으로 식별한다.
                      동일 조합의 활성 문제가 있으면 재사용하고, 없으면 새 문제를 생성해 연결한다.
                    - gymDifficultyId 생략(null) 시 "난이도 미지정" 문제로 연결된다.
                    - 발급된 URL 로 영상을 PUT 업로드한 뒤 반드시 업로드 완료 확정(confirm) API 를 호출해야 한다.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "기록 생성 및 업로드 URL 발급 성공"),
        @ApiResponse(responseCode = "400",
                description = "필수 값 누락(gymId, gymHoldColorId, climbResult, fileExtension), "
                        + "fileExtension 형식 오류(2~5자 영숫자) 또는 미지원 확장자(mp4/mov/webm 외), "
                        + "미래의 climbDate, content 500자 초과, climbResult 허용 외 값, "
                        + "요청 gymId 와 다른 암장의 분류",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = {
                                @ExampleObject(name = "필수 값 누락·형식 오류·content 500자 초과", value = """
                                        {"success": false, "code": "METHOD_ARGUMENT_NOT_VALID", "message": "gymHoldColorId: gymHoldColorId is required", "data": null}
                                        """),
                                @ExampleObject(name = "미래 climbDate(사용자 기준 지역의 오늘 초과)", value = """
                                        {"success": false, "code": "RECORD_FUTURE_CLIMB_DATE_NOT_ALLOWED", "message": "climbDate must not be in the future", "data": null}
                                        """),
                                @ExampleObject(name = "미지원 확장자", value = """
                                        {"success": false, "code": "RECORD_UNSUPPORTED_FILE_EXTENSION", "message": "Unsupported video file extension", "data": null}
                                        """),
                                @ExampleObject(name = "climbResult 허용 외 값", value = """
                                        {"success": false, "code": "BAD_REQUEST", "message": "climbResult: 'DONE' 은(는) 허용되지 않는 값입니다. 가능한 값: [SUCCESS, FAIL]", "data": null}
                                        """)
                        })),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """)))
    })
    UploadUrlResponse createPendingRecordWithUploadUrl(
            @Parameter(hidden = true) Long userId,
            UploadUrlRequest request
    );

    @Operation(summary = "업로드 완료 확정",
            description = """
                    Presigned URL 로 S3 업로드를 마친 뒤 호출한다. 기록이 PENDING → PROCESSING 으로 전이된다.

                    - 커밋 후 비동기 후처리(영상 검증·썸네일 추출)가 시작되어 성공 시 COMPLETED, 실패 시 FAILED 가 된다.
                    - 이미 처리 중이거나 완료된 기록에 다시 보내면 상태를 바꾸지 않고 현재 상태를 200으로 돌려준다(응답 유실 뒤 재시도 대비).
                    - 확정 없이 7일이 지난 PENDING 기록은 자동 삭제되며, 삭제된 기록은 확정할 수 없다(409).
                    - 기준(최대 1080p·30fps·H.264 mp4)을 넘는 고화질 영상은 후처리 중 서빙 최적화 트랜스코딩된다.
                    - 본인 기록만 확정할 수 있다.
                    """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "확정 성공 또는 이미 확정됨(status=PROCESSING 또는 COMPLETED)"),
        @ApiResponse(responseCode = "401", description = "인증되지 않은 사용자",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "UNAUTHORIZED", "message": "Unauthorized", "data": null}
                                """))),
        @ApiResponse(responseCode = "403", description = "본인 기록이 아님",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RECORD_FORBIDDEN", "message": "You are not the owner of this record", "data": null}
                                """))),
        @ApiResponse(responseCode = "404", description = "존재하지 않는 기록",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = @ExampleObject(value = """
                                {"success": false, "code": "RECORD_NOT_FOUND", "message": "Record not found", "data": null}
                                """))),
        @ApiResponse(responseCode = "409", description = "실패(FAILED)한 기록(영상 교체로 복구) 또는 삭제된 기록 / 같은 세션 동시 수정",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = com.limbing.limbing.common.web.ApiResponse.class),
                        examples = {
                                @ExampleObject(name = "실패(FAILED)한 기록", value = """
                                        {"success": false, "code": "RECORD_INVALID_STATUS", "message": "Record is not in a confirmable state", "data": null}
                                        """),
                                @ExampleObject(name = "삭제된 기록", value = """
                                        {"success": false, "code": "RECORD_ALREADY_DELETED", "message": "Record has already been deleted", "data": null}
                                        """),
                                @ExampleObject(name = "같은 세션을 다른 요청이 먼저 고침", value = """
                                        {"success": false, "code": "WORKOUT_SESSION_CONFLICT", "message": "The workout session was modified by another request; reload it and retry", "data": null}
                                        """)
                        }))
    })
    ConfirmUploadResponse confirmUpload(
            @Parameter(hidden = true) Long userId,
            @Parameter(description = "기록(영상) ID", example = "1") Long recordId
    );
}
