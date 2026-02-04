package com.fnb.tracking.dto.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LdapSearchResponse {
    private String statusCode;
    private String statusMessage;
    
    @JsonProperty("metaData")
    private Metadata metadata;
    
    public LdapSearchResponse() {}
    
    public String getStatusCode() { return statusCode; }
    public void setStatusCode(String statusCode) { this.statusCode = statusCode; }
    public String getStatusMessage() { return statusMessage; }
    public void setStatusMessage(String statusMessage) { this.statusMessage = statusMessage; }
    public Metadata getMetadata() { return metadata; }
    public void setMetadata(Metadata metadata) { this.metadata = metadata; }
    
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Metadata {
        private String timestamp;
        private String transactionId;
        
        @JsonProperty("userPrincipalName")
        private String userPrincipalName;
        
        @JsonProperty("mail")
        private String mail;
        
        @JsonProperty("commonName")
        private String commonName;
        
        @JsonProperty("otherNames")
        private String otherNames;
        
        @JsonProperty("displayName")
        private String displayName;
        
        private String location;
        
        @JsonProperty("businessCategory")
        private String businessCategory;
        
        @JsonProperty("employeeType")
        private String employeeType;
        
        private String manager;
        
        @JsonProperty("number")
        private String number;
        
        private List<String> groups;
        
        public String getTimestamp() { return timestamp; }
        public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
        public String getTransactionId() { return transactionId; }
        public void setTransactionId(String transactionId) { this.transactionId = transactionId; }
        public String getUserPrincipalName() { return userPrincipalName; }
        public void setUserPrincipalName(String userPrincipalName) { this.userPrincipalName = userPrincipalName; }
        public String getMail() { return mail; }
        public void setMail(String mail) { this.mail = mail; }
        public String getCommonName() { return commonName; }
        public void setCommonName(String commonName) { this.commonName = commonName; }
        public String getOtherNames() { return otherNames; }
        public void setOtherNames(String otherNames) { this.otherNames = otherNames; }
        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }
        public String getLocation() { return location; }
        public void setLocation(String location) { this.location = location; }
        public String getBusinessCategory() { return businessCategory; }
        public void setBusinessCategory(String businessCategory) { this.businessCategory = businessCategory; }
        public String getEmployeeType() { return employeeType; }
        public void setEmployeeType(String employeeType) { this.employeeType = employeeType; }
        public String getManager() { return manager; }
        public void setManager(String manager) { this.manager = manager; }
        public String getNumber() { return number; }
        public void setNumber(String number) { this.number = number; }
        public List<String> getGroups() { return groups; }
        public void setGroups(List<String> groups) { this.groups = groups; }
    }
}

