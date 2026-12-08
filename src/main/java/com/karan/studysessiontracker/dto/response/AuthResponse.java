package com.karan.studysessiontracker.dto.response;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@Getter 
@Setter 
@NoArgsConstructor 
@AllArgsConstructor
public class AuthResponse {
    
    /** Short-lived access token; send it as "Authorization: Bearer <token>". */
    private String token;
    private String username;
    /** Seconds until the access token expires. */
    private long expiresIn;
    private UserResponse user;
    /** True when the password was right but the account also needs an authenticator code; token and user are then null. */
    private boolean twoFactorRequired;
    /** Sent back to /api/auth/2fa together with the code. Valid for five minutes. */
    private String challenge;

    public static AuthResponse challenge(String username, String challenge) {
        return new AuthResponse(null, username, 0, null, true, challenge);
    }
    
}
