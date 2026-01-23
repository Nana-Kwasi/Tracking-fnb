package com.fnb.tracking.dto;

import jakarta.validation.constraints.NotBlank;

public class Login2FARequest {
    
    @NotBlank(message = "Token value must be provided")
    private String token;
    
    public Login2FARequest() {}
    
    public Login2FARequest(String token) {
        this.token = token;
    }
    
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
}

