-- 회차 이벤트(ContestRoundSettledEvent 등)에 첫 구독자가 생기면 Modulith 가 발행 트랜잭션 안에서 페이로드를 저장한다.
-- 정산 이벤트는 참가자 약 120명에서 4000자를 넘고 500명 청크 이벤트도 한계 근처라, VARCHAR(4000) 이면
-- 발행 트랜잭션(정산 자체)이 롤백된다. ContestVotingEndingSoonEvent 는 ACTIVE 후보 전원(500명 약 16KB)을
-- 청크 없이 싣기 때문에 TEXT(64KB)가 아닌 MEDIUMTEXT 로 넓힌다.
-- completion-mode 가 archive 라 완료 시 이동하는 아카이브 테이블도 함께 넓혀야 한다.
-- 두 ALTER(VARCHAR -> MEDIUMTEXT)는 모두 COPY 재구성이라 실행 중 DML 이 막힌다.
-- EVENT_PUBLICATION 은 모든 모듈의 이벤트 발행 트랜잭션이 쓰므로 ALTER 동안 발행이 대기하고,
-- EVENT_PUBLICATION_ARCHIVE 는 정리 잡이 없어 행 수에 비례해 재구성 시간이 늘어난다. 배포 전 아카이브 행 수를 확인할 것.
-- 테이블 메타데이터 락(MDL)을 오래 기다리면 그 뒤로 운영 쿼리가 줄줄이 막힌다. 5초 안에 못 잡으면 실패시켜
-- Green 기동만 실패하게 하고(Blue 는 계속 서비스), 트래픽이 적은 때 재배포한다. 두 번째 ALTER 에서 실패하면 첫 번째는
-- 이미 적용된 상태라 flyway repair 후 재실행한다(같은 MODIFY 라 재실행해도 무해).
-- Flyway 는 앱 커넥션 풀을 쓰므로 끝에서 세션 값을 되돌려야 풀에 반납된 커넥션에 남지 않는다.
SET SESSION lock_wait_timeout = 5;
ALTER TABLE EVENT_PUBLICATION MODIFY COLUMN SERIALIZED_EVENT MEDIUMTEXT NOT NULL;
ALTER TABLE EVENT_PUBLICATION_ARCHIVE MODIFY COLUMN SERIALIZED_EVENT MEDIUMTEXT NOT NULL;
SET SESSION lock_wait_timeout = DEFAULT;
