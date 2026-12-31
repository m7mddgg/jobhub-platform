package com.jobs.jobhub.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AccountMailTest {
    @Test
    void sendsOnlyThroughAGoogleAppsScriptAddress() {
        assertTrue(new AccountMail(" https://script.google.com/macros/s/AKfy_example-1/exec\n").enabled());
        assertTrue(new AccountMail("https://script.google.com/a/macros/example.org/s/AKfy/exec").enabled());
        for (String url : new String[]{"", "http://script.google.com/macros/s/AKfy/exec",
                "https://script.google.com/macros/s/AKfy/dev", "https://script.google.com.example.org/macros/s/AKfy/exec",
                "https://script.google.com/home/projects/AKfy/edit"}) {
            assertFalse(new AccountMail(url).enabled(), url);
        }
    }
}
