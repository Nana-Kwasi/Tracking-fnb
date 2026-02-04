package com.fnb.tracking.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class LoginResponse {
    private String token;
    
    @JsonProperty("fNumber")
    private String fNumber;
    
    private String role;
    
    // LDAP user metadata
    private String displayName;
    private String commonName;
    private String email;
    private String department;
    private String location;
    private String manager;
    
    public LoginResponse() {}
    
    public LoginResponse(String token, String fNumber, String role) {
        this.token = token;
        this.fNumber = fNumber;
        this.role = role;
    }
    
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getFNumber() { return fNumber; }
    public void setFNumber(String fNumber) { this.fNumber = fNumber; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    
    public String getCommonName() { return commonName; }
    public void setCommonName(String commonName) { this.commonName = commonName; }
    
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getManager() { return manager; }
    public void setManager(String manager) { this.manager = manager; }
}
