package com.fnb.tracking.dto.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LdapClientResponse {
    
    private String statusCode;
    private String statusMessage;
    private Object metaData;
    private String serverTimestamp;
    
    public LdapClientResponse() {}
    
    // Getters and Setters
    public String getStatusCode() { return statusCode; }
    public void setStatusCode(String statusCode) { this.statusCode = statusCode; }
    
    public String getStatusMessage() { return statusMessage; }
    public void setStatusMessage(String statusMessage) { this.statusMessage = statusMessage; }
    
    public Object getMetaData() { return metaData; }
    public void setMetaData(Object metaData) { this.metaData = metaData; }
    
    public String getServerTimestamp() { return serverTimestamp; }
    public void setServerTimestamp(String serverTimestamp) { this.serverTimestamp = serverTimestamp; }
}

