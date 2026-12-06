package com.limbing.limbing.record.internal.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.limbing.limbing.gym.ProposedSchemeItem;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * [INTERNAL] 아직 확정되지 않은 분류 항목을 기록에 지정할 때 쓰는 요청 조각.
 *
 * <p>새 색·라벨은 반드시 체계 제보(GYM-007/008)를 먼저 거치므로 {@code reportId} 가 항상 있다.
 * 서버는 그 제보 payload 에 담긴 항목인지 확인한 뒤에만 검수 대기 행을 만든다.
 *
 * <p>홀드 색이면 {@code hexCode} 만, 난이도면 색 축은 {@code hexCode} / 라벨 축은 {@code label} 만 채운다.
 */
@Schema(description = "제보로 제안된(미확정) 분류 항목")
public record NewSchemeItemRequest(

        @Schema(description = "체계 제보 ID", example = "42", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "reportId is required")
        Long reportId,

        @Schema(description = "제안된 색상(#RRGGBB). label 과 둘 중 하나만", example = "#FF8800")
        @Pattern(regexp = NewSchemeItemRequest.HEX_PATTERN, message = "hexCode must be a #RRGGBB color")
        String hexCode,

        @Schema(description = "제안된 라벨. hexCode 와 둘 중 하나만. 라벨 축 난이도에만 쓴다", example = "V5")
        @Size(max = 50, message = "label must be at most 50 characters")
        String label
) {

    /** gym 모듈의 HexColor.PATTERN 은 internal 이라 참조할 수 없어 같은 규칙을 여기 둔다. */
    static final String HEX_PATTERN = "^#[0-9A-Fa-f]{6}$";

    /** 값이 둘 다 있거나 둘 다 없으면 어느 항목을 가리키는지 확정할 수 없다. */
    @JsonIgnore
    @AssertTrue(message = "exactly one of hexCode or label is required")
    public boolean isValueExclusive() {
        return (hexCode == null) != (label == null);
    }

    public ProposedSchemeItem toProposal() {
        return new ProposedSchemeItem(reportId, hexCode, label);
    }
}
