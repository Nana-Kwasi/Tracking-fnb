package com.fnb.tracking.dto;

import java.util.List;

public class SignOffRequestDTO {
    private List<String> emails;
    
    public SignOffRequestDTO() {}
    
    public List<String> getEmails() { return emails; }
    public void setEmails(List<String> emails) { this.emails = emails; }
}

