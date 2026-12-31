package com.jobs.jobhub.service;

// Websites that confirm who a visitor is. Both give only a name and an email address.
public enum SocialProvider {
    google("https://accounts.google.com/o/oauth2/v2/auth", "https://oauth2.googleapis.com/token",
            "https://openidconnect.googleapis.com/v1/userinfo", true),
    linkedin("https://www.linkedin.com/oauth/v2/authorization", "https://www.linkedin.com/oauth/v2/accessToken",
            "https://api.linkedin.com/v2/userinfo", false);

    final String authorizeUrl;
    final String tokenUrl;
    final String userInfoUrl;
    // PKCE. LinkedIn does not document it for websites.
    final boolean proofKey;

    SocialProvider(String authorizeUrl, String tokenUrl, String userInfoUrl, boolean proofKey) {
        this.authorizeUrl = authorizeUrl;
        this.tokenUrl = tokenUrl;
        this.userInfoUrl = userInfoUrl;
        this.proofKey = proofKey;
    }
}
