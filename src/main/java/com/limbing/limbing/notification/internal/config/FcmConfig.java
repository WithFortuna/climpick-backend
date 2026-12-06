package com.limbing.limbing.notification.internal.config;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Base64;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;

/**
 * [INTERNAL] FCM 빈 구성. {@code notification.push.enabled=true} 일 때만 로드되어 로컬·CI 는 Firebase 없이 기동한다.
 */
@Configuration
@ConditionalOnProperty(name = "notification.push.enabled", havingValue = "true")
class FcmConfig {

    static final String APP_NAME = "limbing";

    // FirebaseApp 은 JVM 전역 레지스트리에 이름으로 등록된다. 같은 JVM 에서 컨텍스트가 두 번 뜨면(테스트 컨텍스트 캐시)
    // 같은 이름으로 다시 initializeApp 하다 IllegalStateException 이 나므로 이미 있으면 재사용하고, 종료 시 delete 로 지운다.
    @Bean(destroyMethod = "delete")
    FirebaseApp firebaseApp(NotificationPushProperties properties) {
        return FirebaseApp.getApps().stream()
                .filter(app -> APP_NAME.equals(app.getName()))
                .findFirst()
                .orElseGet(() -> FirebaseApp.initializeApp(FirebaseOptions.builder()
                        .setCredentials(loadCredentials(properties.fcm().credentials()))
                        .build(), APP_NAME));
    }

    @Bean
    FirebaseMessaging firebaseMessaging(FirebaseApp firebaseApp) {
        return FirebaseMessaging.getInstance(firebaseApp);
    }

    static GoogleCredentials loadCredentials(String credentials) {
        if (!StringUtils.hasText(credentials)) {
            throw new IllegalStateException(
                    "notification.push.enabled=true 이면 notification.push.fcm.credentials(서비스 계정 JSON base64 또는 파일 경로)가 필요하다");
        }
        try {
            return GoogleCredentials.fromStream(new ByteArrayInputStream(readServiceAccountJson(credentials.strip())));
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("FCM 서비스 계정 자격증명을 읽을 수 없다", e);
        }
    }

    private static byte[] readServiceAccountJson(String credentials) throws IOException {
        if (isExistingFile(credentials)) {
            return Files.readAllBytes(Path.of(credentials));
        }
        return Base64.getDecoder().decode(credentials);
    }

    // base64 문자열은 경로로 해석하면 너무 길거나 유효하지 않을 수 있다. 그 경우 파일이 아닌 것으로 본다.
    private static boolean isExistingFile(String candidate) {
        try {
            return Files.isRegularFile(Path.of(candidate));
        } catch (InvalidPathException e) {
            return false;
        }
    }
}
