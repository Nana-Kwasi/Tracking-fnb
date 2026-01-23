package com.fnb.tracking.dto.ldap;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LdapUserDetails {
    
    @JsonProperty("sAMAccountName")
    private String sAMAccountName;
    
    private String mobile;
    
    @JsonProperty("userPrincipalName")
    private String userPrincipalName;
    
    private String mail;
    
    @JsonProperty("commonName")
    private String commonName;
    
    @JsonProperty("distinguishedName")
    private String distinguishedName;
    
    private String surname;
    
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
    
    private List<String> permissions;
    
    @JsonProperty("memberOf")
    private List<String> memberOf;
    
    // Getters and Setters
    public String getSAMAccountName() { return sAMAccountName; }
    public void setSAMAccountName(String sAMAccountName) { this.sAMAccountName = sAMAccountName; }
    
    public String getMobile() { return mobile; }
    public void setMobile(String mobile) { this.mobile = mobile; }
    
    public String getUserPrincipalName() { return userPrincipalName; }
    public void setUserPrincipalName(String userPrincipalName) { this.userPrincipalName = userPrincipalName; }
    
    public String getMail() { return mail; }
    public void setMail(String mail) { this.mail = mail; }
    
    public String getCommonName() { return commonName; }
    public void setCommonName(String commonName) { this.commonName = commonName; }
    
    public String getDistinguishedName() { return distinguishedName; }
    public void setDistinguishedName(String distinguishedName) { this.distinguishedName = distinguishedName; }
    
    public String getSurname() { return surname; }
    public void setSurname(String surname) { this.surname = surname; }
    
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
    
    public List<String> getPermissions() { return permissions; }
    public void setPermissions(List<String> permissions) { this.permissions = permissions; }
    
    public List<String> getMemberOf() { return memberOf; }
    public void setMemberOf(List<String> memberOf) { this.memberOf = memberOf; }
}

