# 소스코드 일부 — 랭킹 및 영상 업로드

사용자 랭킹과 영상 업로드 코드만 분리한 레포지토리입니다.

## 기술 스택

| 구분            | 사용 기술                                |
| --------------- | ---------------------------------------- |
| 언어·프레임워크 | Java 21, Spring Boot 4.0.6               |
| 아키텍처        | Spring Modulith                          |
| 데이터          | MySQL, Spring Data JPA, QueryDSL, Flyway |
| 캐시            | Redis                                    |
| 메시징          | RabbitMQ                                 |
| 스토리지        | AWS S3, Cloudflare R2                    |
| 푸시 알림       | Firebase Admin SDK (FCM)                 |
| 영상 처리       | JAVE2 (ffmpeg)                           |
| 스케줄링        | ShedLock (분산 스케줄러 락)              |
| 모니터링        | Micrometer, Prometheus                   |
| 테스트          | JUnit 5, Testcontainers                  |

## 다루는 범위

| 모듈                                     | 포함 정도                                                                       |
| ---------------------------------------- | ------------------------------------------------------------------------------- |
| rank(사용자 랭킹)                        | 전체                                                                            |
| record(운동 기록)                        | 영상 업로드 부분 (presigned 발급, 업로드 확정, outbox, DLQ, 배치 업로드 멱등키) |
| notification(알림)                       | 랭크 성취 알림, 티어 승급 연출 신호                                             |
| common(공용 모듈)                        | 전체                                                                            |
| gym, crew, user, experiment, translation | 공개 API만 포함                                                                 |
| video-core(영상 후처리 공통 라이브러리)  | 전체                                                                            |

빠진 것: 다른 기능(댓글, 피드, 크루, 대회 등), 랭킹 기능 개선(아직 설계단계), 인프라, 운영 설정.

## 빌드와 테스트

- `./gradlew build` : 컴파일, 단위 테스트, 모듈 구조 검증(`ModularityTests`)
- 통합 테스트는 원본에서 Testcontainers(MySQL, Redis, RabbitMQ)로 동작

## Spring Modulith

- 모듈은 `com.limbing.limbing` 바로 아래 패키지다. `internal` 하위는 다른 모듈이 참조 불가능
- 모듈 다이어그램: `docs/modulith/` (Documenter 산출물). 전체 구성은 [components.puml](docs/modulith/components.puml).

## 코드 위치

### 랭킹 점수 계산 (레이팅)

레이팅 저장은 처음 user 모듈 `user_stats` 에 있었고(V57) 이후 rank 모듈 `rank_user_ratings` 로 옮겼다(V89).

| 내용                                                                | 위치                                                                                                                                                                                                                    |
| ------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| rating_version 조건부 UPDATE (낡은 계산 버리기)                     | [UserRatingJpaRepository.java:32-55](src/main/java/com/limbing/limbing/rank/internal/rating/repository/UserRatingJpaRepository.java#L32-L55)                                                                            |
| 모집단 변경 시 version 증가 (upsert)                                | [UserRatingJpaRepository.java:14-27](src/main/java/com/limbing/limbing/rank/internal/rating/repository/UserRatingJpaRepository.java#L14-L27)                                                                            |
| 기록 저장 트랜잭션 안에서 이벤트를 받아 version 증가                | [RatingVersionBumpListener.java:12-37](src/main/java/com/limbing/limbing/rank/internal/rating/event/RatingVersionBumpListener.java#L12-L37)                                                                             |
| version 증가 서비스 (트랜잭션 필수)                                 | [RatingVersionService.java:18-35](src/main/java/com/limbing/limbing/rank/internal/rating/RatingVersionService.java#L18-L35)                                                                                             |
| 계산 시작 시 version 읽고 반영                                      | [RatingRefreshService.java:37-62](src/main/java/com/limbing/limbing/rank/internal/rating/RatingRefreshService.java#L37-L62)                                                                                             |
| 재계산 전용 스레드 풀, 버린 대안(풀 크기 1) 설명                    | [RatingAsyncConfig.java:13-22](src/main/java/com/limbing/limbing/rank/internal/config/RatingAsyncConfig.java#L13-L22), [빈 정의](src/main/java/com/limbing/limbing/rank/internal/config/RatingAsyncConfig.java#L29-L48) |
| 스키마: 최초 user_stats 컬럼                                        | [V57add_user_rating.sql:17-21](src/main/resources/db/migration/V57__add_user_rating.sql#L17-L21)                                                                                                                        |
| 스키마: rank 모듈 테이블로 이전                                     | [V89create_rank_user_ratings.sql:6-29](src/main/resources/db/migration/V89__create_rank_user_ratings.sql#L6-L29)                                                                                                        |
| 테스트: 계산 중 version 이 올라가면 낡은 결과 폐기 (통합, 컴파일만) | [RatingStoreIntegrationTest.java:144-160](src/test/java/com/limbing/limbing/rank/internal/rating/RatingStoreIntegrationTest.java#L144-L160)                                                                             |
| 테스트: version 증가와 쓰기 트랜잭션 롤백 (통합, 컴파일만)          | [RatingVersionBumpTransactionIntegrationTest.java](src/test/java/com/limbing/limbing/rank/internal/rating/RatingVersionBumpTransactionIntegrationTest.java)                                                             |
| 테스트: 레이팅 계산 (단위, 실행됨)                                  | [RatingCalculatorTest.java](src/test/java/com/limbing/limbing/rank/internal/rating/RatingCalculatorTest.java)                                                                                                           |

### 랭크 성취 알림 · 티어 승급 연출

| 내용                                                        | 위치                                                                                                                                                                                                                                                                                                             |
| ----------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 성취 판정 진입점                                            | [RatingAchievementEvaluator.java:50-57](src/main/java/com/limbing/limbing/rank/internal/achievement/service/RatingAchievementEvaluator.java#L50-L57)                                                                                                                                                             |
| RankAchievementsUnlockedEvent 발행                          | [RatingAchievementEvaluator.java:72-81](src/main/java/com/limbing/limbing/rank/internal/achievement/service/RatingAchievementEvaluator.java#L72-L81)                                                                                                                                                             |
| TierCelebrationPendingEvent 발행                            | [RatingAchievementEvaluator.java:87-92](src/main/java/com/limbing/limbing/rank/internal/achievement/service/RatingAchievementEvaluator.java#L87-L92)                                                                                                                                                             |
| 티어 승급 연출 조회·확인 API (GET, POST seen)               | [TierCelebrationController.java:25-34](src/main/java/com/limbing/limbing/rank/internal/celebration/controller/TierCelebrationController.java#L25-L34)                                                                                                                                                            |
| 대기 중인 연출 조회                                         | [TierCelebrationQueryService.java:30](src/main/java/com/limbing/limbing/rank/internal/celebration/service/TierCelebrationQueryService.java#L30)                                                                                                                                                                  |
| 연출을 본 것으로 표시                                       | [TierCelebrationSeenService.java:37](src/main/java/com/limbing/limbing/rank/internal/celebration/service/TierCelebrationSeenService.java#L37)                                                                                                                                                                    |
| 연출 대상 티어 판정                                         | [TierCelebrationReconciler.java:28-35](src/main/java/com/limbing/limbing/rank/internal/celebration/service/TierCelebrationReconciler.java#L28-L35)                                                                                                                                                               |
| 성취 알림 리스너 (`@Async` + `@TransactionalEventListener`) | [RankAchievementNotificationListener.java:32-51](src/main/java/com/limbing/limbing/notification/internal/adapter/in/event/RankAchievementNotificationListener.java#L32-L51), [handle](src/main/java/com/limbing/limbing/notification/internal/adapter/in/event/RankAchievementNotificationListener.java#L83-L85) |
| 성취 → 알림 payload 변환                                    | [RankAchievementPayloadMapper.java:14-24](src/main/java/com/limbing/limbing/notification/internal/adapter/in/event/RankAchievementPayloadMapper.java#L14-L24)                                                                                                                                                    |
| 티어 승급 연출 무음 푸시 리스너                             | [TierCelebrationSilentPushListener.java:32-34](src/main/java/com/limbing/limbing/notification/internal/adapter/in/event/TierCelebrationSilentPushListener.java#L32-L34)                                                                                                                                          |
| FCM 알림 푸시 발송 어댑터                                   | [FcmPushSender.java:14-19](src/main/java/com/limbing/limbing/notification/internal/adapter/out/push/FcmPushSender.java#L14-L19)                                                                                                                                                                                  |
| FCM 무음(data) 푸시 발송 어댑터                             | [FcmSilentPushSender.java:18-27](src/main/java/com/limbing/limbing/notification/internal/adapter/out/push/FcmSilentPushSender.java#L18-L27)                                                                                                                                                                      |

### 영상 업로드

| 내용                                             | 위치                                                                                                                                                      |
| ------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------- |
| presigned URL 발급                               | [PresignedUrlGenerator.java:38-61](src/main/java/com/limbing/limbing/record/internal/infra/PresignedUrlGenerator.java#L38-L61)                            |
| 기록 등록과 업로드 URL 발급                      | [RecordRegistrationService.java:53-84](src/main/java/com/limbing/limbing/record/internal/service/RecordRegistrationService.java#L53-L84)                  |
| 업로드 확정, 같은 트랜잭션에서 outbox 저장       | [RecordConfirmService.java:36-65](src/main/java/com/limbing/limbing/record/internal/service/RecordConfirmService.java#L36-L65)                            |
| outbox 적재                                      | [RecordProcessingOutboxService.java:38-42](src/main/java/com/limbing/limbing/record/internal/service/RecordProcessingOutboxService.java#L38-L42)          |
| outbox 엔티티                                    | [RecordProcessingOutbox.java:19-30](src/main/java/com/limbing/limbing/record/internal/domain/RecordProcessingOutbox.java#L19-L30)                         |
| outbox 스키마                                    | [V20add_record_processing_outbox.sql:4-17](src/main/resources/db/migration/V20__add_record_processing_outbox.sql#L4-L17)                                  |
| SKIP LOCKED 쿼리                                 | [RecordProcessingOutboxRepository.java:14-34](src/main/java/com/limbing/limbing/record/internal/repository/RecordProcessingOutboxRepository.java#L14-L34) |
| 발행 대상 회수 (`claimForPublish`)               | [RecordProcessingOutboxService.java:44-61](src/main/java/com/limbing/limbing/record/internal/service/RecordProcessingOutboxService.java#L44-L61)          |
| publisher confirm 콜백 등록                      | [RecordVideoOutboxPublisher.java:38-45](src/main/java/com/limbing/limbing/record/internal/messaging/RecordVideoOutboxPublisher.java#L38-L45)              |
| outbox sweep                                     | [RecordVideoOutboxPublisher.java:46-54](src/main/java/com/limbing/limbing/record/internal/messaging/RecordVideoOutboxPublisher.java#L46-L54)              |
| confirm 수신 처리 (`onConfirm`)                  | [RecordVideoOutboxPublisher.java:70-83](src/main/java/com/limbing/limbing/record/internal/messaging/RecordVideoOutboxPublisher.java#L70-L83)              |
| publisher-confirm-type, publisher-returns 설정   | [messaging.yml:7-8](src/main/resources/config/messaging.yml#L7-L8)                                                                                        |
| 발행 전용 RabbitTemplate 빈                      | [RecordVideoRabbitConfig.java:106-116](src/main/java/com/limbing/limbing/record/internal/config/RecordVideoRabbitConfig.java#L106-L116)                   |
| DLX/DLQ 선언: 처리 요청                          | [RecordVideoRabbitConfig.java:55-78](src/main/java/com/limbing/limbing/record/internal/config/RecordVideoRabbitConfig.java#L55-L78)                       |
| DLX/DLQ 선언: 처리 완료                          | [RecordVideoRabbitConfig.java:80-104](src/main/java/com/limbing/limbing/record/internal/config/RecordVideoRabbitConfig.java#L80-L104)                     |
| 처리 요청 DLQ 리스너                             | [RecordVideoDlqListener.java:27-30](src/main/java/com/limbing/limbing/record/internal/messaging/RecordVideoDlqListener.java#L27-L30)                      |
| 처리 완료 DLQ 리스너                             | [RecordVideoCompletedDlqListener.java:33-35](src/main/java/com/limbing/limbing/record/internal/messaging/RecordVideoCompletedDlqListener.java#L33-L35)    |
| 배치 업로드 멱등키: workout_sessions 유니크 제약 | [V45add_workout_sessions_and_record_attempt_count.sql:23](src/main/resources/db/migration/V45__add_workout_sessions_and_record_attempt_count.sql#L23)     |
| 배치 업로드 멱등키: idempotency_keys 유니크 제약 | [V100add_idempotency_keys.sql:24](src/main/resources/db/migration/V100__add_idempotency_keys.sql#L24)                                                     |
| 배치 등록: 멱등키로 기존 세션 조회               | [RecordBatchCreateService.java:70-79](src/main/java/com/limbing/limbing/record/internal/service/RecordBatchCreateService.java#L70-L79)                    |
| 배치 등록: 세션 생성, 유니크 위반 처리           | [RecordBatchCreateService.java:125-144](src/main/java/com/limbing/limbing/record/internal/service/RecordBatchCreateService.java#L125-L144)                |
| 배치 등록 엔드포인트                             | [RecordController.java:38-50](src/main/java/com/limbing/limbing/record/internal/controller/RecordController.java#L38-L50)                                 |
