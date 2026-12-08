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
    
}
