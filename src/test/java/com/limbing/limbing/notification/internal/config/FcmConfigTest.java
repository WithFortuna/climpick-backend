package com.limbing.limbing.notification.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.limbing.limbing.support.FakeFirebaseServiceAccount;

/**
 * 실제 Firebase 프로젝트 없이 자격증명 파싱과 FirebaseApp 초기화(네트워크 없음)가 되는지 검증한다.
 * 의존성 구성이 바뀌어 초기화 경로의 클래스가 빠지면(예: google-http-client-jackson2) 여기서 드러난다.
 */
@DisplayName("FcmConfig 단위 테스트")
class FcmConfigTest {

    private final FcmConfig fcmConfig = new FcmConfig();

    @AfterEach
    void tearDown() {
        FirebaseApp.getApps().forEach(FirebaseApp::delete);
    }

    @Test
    @DisplayName("base64 로 인코딩한 서비스 계정 JSON 으로 FirebaseApp 과 FirebaseMessaging 을 만든다")
    void shouldInitializeFirebase_whenCredentialsAreBase64Json() throws Exception {
        // given
        String base64 = FakeFirebaseServiceAccount.base64Json();
        NotificationPushProperties properties = new NotificationPushProperties(true, true, new NotificationPushProperties.Fcm(base64));

        // when
        FirebaseApp app = fcmConfig.firebaseApp(properties);
        FirebaseMessaging messaging = fcmConfig.firebaseMessaging(app);

        // then
        assertThat(app.getName()).isEqualTo(FcmConfig.APP_NAME);
        assertThat(messaging).isNotNull();
        assertThat(fcmConfig.firebaseApp(properties)).isSameAs(app);
    }

    @Test
    @DisplayName("서비스 계정 JSON 파일 경로로도 자격증명을 읽는다")
    void shouldLoadCredentials_whenCredentialsIsFilePath(@TempDir Path tempDir) throws Exception {
        // given
        Path file = tempDir.resolve("service-account.json");
        Files.writeString(file, FakeFirebaseServiceAccount.json());

        // when
        GoogleCredentials credentials = FcmConfig.loadCredentials(file.toString());

        // then
        assertThat(credentials).isInstanceOf(ServiceAccountCredentials.class);
        assertThat(((ServiceAccountCredentials) credentials).getClientEmail()).isEqualTo(FakeFirebaseServiceAccount.CLIENT_EMAIL);
    }

    @Test
    @DisplayName("자격증명이 비어 있거나 해석할 수 없으면 기동을 막는 예외를 던진다")
    void shouldFailFast_whenCredentialsMissingOrUnreadable() {
        assertThatThrownBy(() -> FcmConfig.loadCredentials(" "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("notification.push.fcm.credentials");
        assertThatThrownBy(() -> FcmConfig.loadCredentials("not-base64-and-not-a-file!!"))
                .isInstanceOf(IllegalStateException.class);
    }
}
