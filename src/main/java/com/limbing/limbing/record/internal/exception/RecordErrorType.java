package com.limbing.limbing.record.internal.exception;

import org.springframework.http.HttpStatus;

import com.limbing.limbing.common.exception.ErrorType;

public enum RecordErrorType implements ErrorType {

    UNSUPPORTED_FILE_EXTENSION(
            HttpStatus.BAD_REQUEST,
            "RECORD_UNSUPPORTED_FILE_EXTENSION",
            "Unsupported video file extension"
    ),
    PRESIGNED_URL_GENERATION_FAILED(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "RECORD_PRESIGNED_URL_FAILED",
            "Failed to generate a presigned upload URL"
    ),
    RECORD_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "RECORD_NOT_FOUND",
            "Record not found"
    ),
    RECORD_FORBIDDEN(
            HttpStatus.FORBIDDEN,
            "RECORD_FORBIDDEN",
            "You are not the owner of this record"
    ),
    INVALID_RECORD_STATUS(
            HttpStatus.CONFLICT,
            "RECORD_INVALID_STATUS",
            "Record is not in a confirmable state"
    ),
    RECORD_NOT_EDITABLE(
            HttpStatus.CONFLICT,
            "RECORD_NOT_EDITABLE",
            "Record is still being processed or is not in an editable state"
    ),
    RECORD_ALREADY_DELETED(
            HttpStatus.CONFLICT,
            "RECORD_ALREADY_DELETED",
            "Record has already been deleted"
    ),
    RECORD_AI_SCORING_NOT_AVAILABLE(
            HttpStatus.CONFLICT,
            "RECORD_AI_SCORING_NOT_AVAILABLE",
            "Record must be a completed video record to be scored"
    ),
    RECORD_AI_SCORING_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "RECORD_AI_SCORING_NOT_FOUND",
            "AI scoring has not been requested for this record"
    ),
    RECORD_VIDEO_NOT_READY(
            HttpStatus.CONFLICT,
            "RECORD_VIDEO_NOT_READY",
            "Record video is not ready to download"
    ),
    INVALID_CURSOR_FORMAT(
        HttpStatus.BAD_REQUEST,
        "CURSOR_NOT_VALID",
        "cursor format is not proper"
    ),
    RECORD_NOT_COMMENTABLE(
        HttpStatus.CONFLICT,
        "RECORD_NOT_COMMENTABLE",
        "Record is not available for comments"
    ),
    INVALID_COMMENT_CONTENT(
        HttpStatus.BAD_REQUEST,
        "COMMENT_CONTENT_NOT_VALID",
        "content must be at most 500 characters, and either content or sticker is required"
    ),
    COMMENT_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "COMMENT_NOT_FOUND",
        "Comment not found"
    ),
    COMMENT_FORBIDDEN(
        HttpStatus.FORBIDDEN,
        "COMMENT_FORBIDDEN",
        "You are not allowed to modify this comment"
    ),
    COMMENT_REPLY_NOT_ALLOWED(
        HttpStatus.BAD_REQUEST,
        "COMMENT_REPLY_NOT_ALLOWED",
        "Cannot reply to a reply; replies are limited to one depth"
    ),
    RECORD_NOT_LIKABLE(
        HttpStatus.CONFLICT,
        "RECORD_NOT_LIKABLE",
        "Record is not available for likes"
    ),
    RECORD_NOT_BOOKMARKABLE(
        HttpStatus.CONFLICT,
        "RECORD_NOT_BOOKMARKABLE",
        "Record is not available for bookmarks"
    ),
    SHARE_LINK_NOT_VALID(
        HttpStatus.NOT_FOUND,
        "SHARE_LINK_NOT_VALID",
        "Share link is not valid or no longer available"
    ),
    REPORT_TARGET_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "REPORT_TARGET_NOT_FOUND",
        "Report target does not exist or has been deleted"
    ),
    REPORT_ALREADY_REPORTED(
        HttpStatus.CONFLICT,
        "REPORT_ALREADY_REPORTED",
        "You have already reported this target"
    ),
    REPORT_REASON_NOT_APPLICABLE(
        HttpStatus.BAD_REQUEST,
        "REPORT_REASON_NOT_APPLICABLE",
        "TAG_MISMATCH reason is only applicable to RECORD reports"
    ),
    REPORT_DETAIL_REQUIRED(
        HttpStatus.BAD_REQUEST,
        "REPORT_DETAIL_REQUIRED",
        "content is required when reason is OTHER"
    ),
    INVALID_REPORT_CONTENT(
        HttpStatus.BAD_REQUEST,
        "REPORT_CONTENT_NOT_VALID",
        "content must be at most 300 characters"
    ),
    CREW_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "CREW_NOT_FOUND",
        "Crew not found"
    ),
    RECORD_ALREADY_OUTDATED(
        HttpStatus.CONFLICT,
        "RECORD_ALREADY_OUTDATED",
        "Record has already been marked as outdated"
    ),
    OUTDATED_REPORT_ALREADY_EXISTS(
        HttpStatus.CONFLICT,
        "OUTDATED_REPORT_ALREADY_EXISTS",
        "You have already reported this record as outdated"
    ),
    OUTDATED_REPORT_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "OUTDATED_REPORT_NOT_FOUND",
        "You have not reported this record as outdated"
    ),
    OUTDATED_REPORT_NOT_CANCELABLE(
        HttpStatus.CONFLICT,
        "OUTDATED_REPORT_NOT_CANCELABLE",
        "Outdated report cannot be canceled after the record has been marked as outdated"
    ),
    RECORD_BATCH_TOO_MANY_RECORDS(
        HttpStatus.BAD_REQUEST,
        "RECORD_BATCH_TOO_MANY_RECORDS",
        "A batch can contain at most 10 videos"
    ),
    RECORD_BATCH_DUPLICATE_CLIENT_RECORD_ID(
        HttpStatus.BAD_REQUEST,
        "RECORD_BATCH_DUPLICATE_CLIENT_RECORD_ID",
        "clientRecordId must be unique within a batch"
    ),
    RECORD_GYM_MISMATCH(
        HttpStatus.BAD_REQUEST,
        "RECORD_GYM_MISMATCH",
        "Record classification must belong to the requested gym"
    ),
    /** 같은 멱등키의 최초 요청이 아직 커밋되지 않았다. 잠시 뒤 재요청하면 최초 생성분을 받는다. */
    RECORD_BATCH_IN_PROGRESS(
        HttpStatus.CONFLICT,
        "RECORD_BATCH_IN_PROGRESS",
        "A batch with the same idempotency key is still being created"
    ),
    GYM_NOT_USABLE(
        HttpStatus.BAD_REQUEST,
        "GYM_IS_NOT_USABLE",
        "암장이 존재하지 않거나 비활성 상태라 기록을 등록할 수 없는 상태입니다."
    ),
    FUTURE_CLIMB_DATE_NOT_ALLOWED(
        HttpStatus.BAD_REQUEST,
        "RECORD_FUTURE_CLIMB_DATE_NOT_ALLOWED",
        "climbDate must not be in the future"
    ),
    /** 본인 기록이지만 이번달 영상 완등이 아니라 하이라이트로 고정할 수 없다. 남의 기록은 404 로 감춘다. */
    HIGHLIGHT_NOT_ELIGIBLE(
        HttpStatus.BAD_REQUEST,
        "RECORD_HIGHLIGHT_NOT_ELIGIBLE",
        "Record is not among this month's video completions"
    ),
    WORKOUT_SESSION_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "WORKOUT_SESSION_NOT_FOUND",
        "Workout session not found"
    ),
    WORKOUT_SESSION_FORBIDDEN(
        HttpStatus.FORBIDDEN,
        "WORKOUT_SESSION_FORBIDDEN",
        "You are not the owner of this workout session"
    ),
    WORKOUT_RECORD_NOT_IN_SESSION(
        HttpStatus.BAD_REQUEST,
        "WORKOUT_RECORD_NOT_IN_SESSION",
        "recordId does not belong to this workout session or is already deleted"
    ),
    WORKOUT_DUPLICATE_RECORD_ITEM(
        HttpStatus.BAD_REQUEST,
        "WORKOUT_DUPLICATE_RECORD_ITEM",
        "The same record is referenced more than once across records and deleteVideoRecordIds, or the clientRecordId is already used in this session"
    ),
    /** 같은 세션을 겹쳐 고쳤다. 뒤에 커밋한 쪽이 받는다 — 다시 읽고 보내면 된다. */
    WORKOUT_SESSION_CONFLICT(
        HttpStatus.CONFLICT,
        "WORKOUT_SESSION_CONFLICT",
        "The workout session was modified by another request; reload it and retry"
    ),
    /** 영상이 붙은 기록은 records 에서 빠뜨리는 것만으로는 지우지 않는다. deleteVideoRecordIds 에 명시해야 지운다. */
    WORKOUT_VIDEO_RECORD_NOT_REMOVABLE(
        HttpStatus.BAD_REQUEST,
        "WORKOUT_VIDEO_RECORD_NOT_REMOVABLE",
        "A record with a video was omitted from records; list it in deleteVideoRecordIds to delete it"
    ),
    /** deleteVideoRecordIds 는 영상 기록 전용이다. 영상 없는 기록은 records 에서 빼면 지워진다. */
    WORKOUT_NOT_VIDEO_RECORD(
        HttpStatus.BAD_REQUEST,
        "WORKOUT_NOT_VIDEO_RECORD",
        "deleteVideoRecordIds may only contain records with a video; omit records without a video from records instead"
    ),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;

    RecordErrorType(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }
}
