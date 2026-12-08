package com.karan.studysessiontracker.dto.response;

import com.karan.studysessiontracker.entity.RefreshToken;

import java.time.Instant;

/** One signed-in device (browser) of the current user. */
public record DeviceSessionResponse(Long id, String device, String ipAddress, Instant lastActiveAt, boolean current) {

    public static DeviceSessionResponse from(RefreshToken token, String currentSessionId) {
        return new DeviceSessionResponse(
                token.getId(),
                token.getUserAgent(),
                token.getIpAddress(),
                token.getCreatedAt(),
                token.getFamilyId().equals(currentSessionId));
    }
}
