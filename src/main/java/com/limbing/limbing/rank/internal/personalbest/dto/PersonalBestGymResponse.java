package com.limbing.limbing.rank.internal.personalbest.dto;

import com.limbing.limbing.gym.GymInfo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "암장")
public record PersonalBestGymResponse(

        @Schema(description = "암장 ID", example = "3")
        Long gymId,

        @Schema(description = "암장 이름", example = "더클라임 강남")
        String name
) {

    public static PersonalBestGymResponse from(GymInfo gym) {
        return new PersonalBestGymResponse(gym.gymId(), gym.name());
    }
}
