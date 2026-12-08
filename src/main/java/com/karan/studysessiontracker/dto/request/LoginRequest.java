package com.karan.studysessiontracker.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Getter 
@Setter 
@NoArgsConstructor
public class LoginRequest {
    
    /** A username or an email address. */
    @NotBlank(message = "Username or email is required")
    @Size(max = 254, message = "Username or email is too long")
    @JsonAlias({"identifier", "email"})
    private String username;

    @NotBlank(message = "Password is required")
    @Size(max = 128, message = "Password must not exceed 128 characters")
    private String password;
}
