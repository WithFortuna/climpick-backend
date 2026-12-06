package com.limbing.limbing.common.web.idempotency;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * [INTERNAL] 요청 지문. 같은 키로 온 요청이 "같은 요청"인지 판정하는 기준이다.
 *
 * <p>메서드·경로·쿼리·본문 바이트를 그대로 해시한다. JSON 을 정규화하지 않으므로 필드 순서가 다르면 다른 요청이다 —
 * 재전송은 같은 바이트를 다시 보내는 것이고, 정규화는 키 재사용 버그를 가려 줄 뿐이다.
 */
public final class RequestFingerprint {

    private RequestFingerprint() {
    }

    public static String of(String method, String requestUri, String queryString, byte[] body) {
        MessageDigest digest = sha256();
        digest.update(method.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) '\n');
        digest.update(requestUri.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) '\n');
        if (queryString != null) {
            digest.update(queryString.getBytes(StandardCharsets.UTF_8));
        }
        digest.update((byte) '\n');
        digest.update(body);
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
