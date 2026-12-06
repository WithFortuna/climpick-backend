package com.limbing.limbing.support;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * Firebase 서비스 계정 JSON 흉내. 키는 매번 새로 만들고 어떤 Google 프로젝트에도 속하지 않는다.
 * FirebaseApp 초기화는 네트워크를 타지 않으므로 이 값으로 컨텍스트 기동까지 검증할 수 있다(실발송은 불가).
 */
public final class FakeFirebaseServiceAccount {

    public static final String CLIENT_EMAIL = "fcm@limbing-test.iam.gserviceaccount.com";

    private FakeFirebaseServiceAccount() {
    }

    public static String json() {
        // JSON 문자열 안의 PEM 이라 줄바꿈은 JSON 이스케이프(\n)로 넣는다. 본문은 한 줄 base64 로 충분하다.
        String pem = "-----BEGIN PRIVATE KEY-----\\n"
                + Base64.getEncoder().encodeToString(generateRsaKeyPair().getPrivate().getEncoded())
                + "\\n-----END PRIVATE KEY-----\\n";
        return """
                {
                  "type": "service_account",
                  "project_id": "limbing-test",
                  "private_key_id": "key-id",
                  "private_key": "%s",
                  "client_email": "%s",
                  "client_id": "1234567890",
                  "token_uri": "https://oauth2.googleapis.com/token"
                }
                """.formatted(pem, CLIENT_EMAIL);
    }

    public static String base64Json() {
        return Base64.getEncoder().encodeToString(json().getBytes(StandardCharsets.UTF_8));
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA 키 생성 불가", e);
        }
    }
}
