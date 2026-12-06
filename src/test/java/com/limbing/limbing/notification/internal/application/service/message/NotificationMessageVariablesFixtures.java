package com.limbing.limbing.notification.internal.application.service.message;

import java.util.List;

/** 렌더러 테스트가 운영과 같은 유형별 변수 구성을 쓰도록 모두 만든다. */
public final class NotificationMessageVariablesFixtures {

    private NotificationMessageVariablesFixtures() {
    }

    public static List<NotificationMessageVariables> all() {
        return List.of(new SocialMessageVariables(), new CrewMessageVariables(), new TierPromotedMessageVariables(),
                new LeaderboardBandEnteredMessageVariables(), new SegmentTop3EnteredMessageVariables(),
                new PersonalBestUpdatedMessageVariables(), new ContestMessageVariables());
    }
}
