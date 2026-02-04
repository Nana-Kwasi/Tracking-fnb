package com.fnb.tracking.dto.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public class LdapSearchRequest {
    @JsonProperty("fNumber")
    private String fNumber;
    
    @JsonProperty("groupdn")
    private List<String> groupdn;
    
    public LdapSearchRequest() {}
    
    public LdapSearchRequest(String fNumber) {
        this.fNumber = fNumber;
        this.groupdn = List.of(); // Empty list by default
    }
    
    public LdapSearchRequest(String fNumber, List<String> groupdn) {
        this.fNumber = fNumber;
        this.groupdn = groupdn != null ? groupdn : List.of();
    }
    
    public String getFNumber() { return fNumber; }
    public void setFNumber(String fNumber) { this.fNumber = fNumber; }
    
    public List<String> getGroupdn() { return groupdn; }
    public void setGroupdn(List<String> groupdn) { this.groupdn = groupdn; }
}

