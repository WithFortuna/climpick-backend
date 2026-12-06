package com.limbing.limbing.common.security.internal.auth;

import java.text.ParseException;
import java.time.Instant;
import java.util.Date;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

import com.limbing.limbing.common.security.internal.infra.AccessTokenBlacklistReader;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JwtTokenParser {
    private static final String TOKEN_TYPE = "ACCESS";

    private final JwtProperties jwtProperties;
    private final AccessTokenBlacklistReader blacklistReader;

    public AuthenticatedUser parseAccessToken(String accessToken) {
        try {
            SignedJWT signedJWT = SignedJWT.parse(accessToken);
            if (!signedJWT.verify(new MACVerifier(jwtProperties.secretBytes()))) {
                throw new BadCredentialsException("Invalid access token signature");
            }

            JWTClaimsSet claims = signedJWT.getJWTClaimsSet();
            validateClaims(claims);

            String jti = claims.getJWTID();
            Long userId = claims.getLongClaim("userId");
            if (isAccessTokenBlacklisted(jti) || isIssuedBeforeUserInvalidation(userId, claims.getIssueTime().toInstant())) {
                throw new BadCredentialsException("Access token is blacklisted");
            }

            Role role = Role.valueOf(claims.getStringClaim("role"));
            boolean onboarded = Boolean.TRUE.equals(claims.getBooleanClaim("onboarded"));
            return new AuthenticatedUser(
                    userId,
                    role,
                    onboarded,
                    jti,
                    claims.getExpirationTime().toInstant()
            );
        } catch (ParseException | JOSEException | IllegalArgumentException e) {
            throw new BadCredentialsException("Invalid access token", e);
        }
    }

	private boolean isIssuedBeforeUserInvalidation(Long userId, Instant issuedAt) {
		// 해당 사용자 아이디로, 탈퇴 여부 키가 redis에 있는지 체크
        return blacklistReader.isIssuedBeforeUserInvalidation(userId, issuedAt);
	}

    boolean isAccessTokenBlacklisted(String accessTokenJti) {
        return blacklistReader.isBlacklisted(accessTokenJti);
    }

    private void validateClaims(JWTClaimsSet claims) throws ParseException {
        if (!jwtProperties.issuer().equals(claims.getIssuer())) {
            throw new BadCredentialsException("Invalid access token issuer");
        }
        if (!TOKEN_TYPE.equals(claims.getStringClaim("tokenType"))) {
            throw new BadCredentialsException("Invalid access token type");
        }
        Date expirationTime = claims.getExpirationTime();
        if (expirationTime == null || expirationTime.before(new Date())) {
            throw new BadCredentialsException("Access token is expired");
        }
        if (claims.getJWTID() == null || claims.getSubject() == null || claims.getLongClaim("userId") == null) {
            throw new BadCredentialsException("Access token has missing claims");
        }
    }
}
