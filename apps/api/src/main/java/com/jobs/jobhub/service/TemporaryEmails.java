package com.jobs.jobhub.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

// Knows the websites that hand out a mailbox for a few minutes. The list is public domain and comes from
// github.com/disposable-email-domains/disposable-email-domains. Copy its blocklist file again to update it.
@Component
public class TemporaryEmails {
    private final Set<String> domains;

    public TemporaryEmails(@Value("classpath:temporary-email-domains.txt") Resource list) throws IOException {
        domains = list.getContentAsString(StandardCharsets.UTF_8).lines().map(String::strip)
                .filter(line -> !line.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    // A listed website also counts with anything in front of it: inbox.mailinator.com.
    public boolean matches(String email) {
        String domain = email.substring(email.lastIndexOf('@') + 1).strip().toLowerCase(Locale.ROOT);
        for (int dot; (dot = domain.indexOf('.')) >= 0; domain = domain.substring(dot + 1)) {
            if (domains.contains(domain)) return true;
        }
        return false;
    }
}
