package com.fnb.tracking.dto.api;

import java.util.List;

public class LdapClientSearchAndAuthenticateRequest {
    
    private String fNumber;
    private String password;
    private String appName;
    private List<String> groupDn;
    
    public LdapClientSearchAndAuthenticateRequest() {}
    
    public LdapClientSearchAndAuthenticateRequest(String fNumber, String password, String appName, List<String> groupDn) {
        this.fNumber = fNumber;
        this.password = password;
        this.appName = appName;
        this.groupDn = groupDn;
    }
    
    // Getters and Setters
    public String getFNumber() { return fNumber; }
    public void setFNumber(String fNumber) { this.fNumber = fNumber; }
    
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    
    public String getAppName() { return appName; }
    public void setAppName(String appName) { this.appName = appName; }
    
    public List<String> getGroupDn() { return groupDn; }
    public void setGroupDn(List<String> groupDn) { this.groupDn = groupDn; }
}

