package com.fnb.tracking.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Component
public class LdapProxyConfig {
    
    @Value("${ldap.proxy.api.allowed.groups:}")
    private String allowedGroupsProp;
    
    public List<String> getAllowedGroups() {
        if (allowedGroupsProp == null || allowedGroupsProp.isBlank()) {
            return null;
        }
        
        return Arrays.stream(allowedGroupsProp.split("\\|"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }
}

