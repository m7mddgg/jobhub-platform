package com.jobs.jobhub.source;

import com.jobs.jobhub.source.FactReader.Pay;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Sentences from real listings.
class FactReaderTest {
    private static final Pay HOURLY = new Pay(new BigDecimal("60"), new BigDecimal("120"), "hour");

    private static Facts read(String title, String text, Pay pay) {
        return FactReader.read(title, text, pay, List.of(), null, null, "https://jobs.example.org/post/1");
    }

    private static Facts read(String text) {
        return read("Role", text, HOURLY);
    }

    @Test
    void tellsWhatTheMoneyIsFor() {
        var task = read("### Pay\n**Pay: $60–$120/hour equivalent, paid per accepted task** (more details below)");
        assertTrue(task.paidPerTask());
        assertEquals("Pay: $60–$120/hour equivalent, paid per accepted task (more details below)", task.payNote());
        assertEquals("$60-120/hr", task.payText());
        var voice = read("Egyptian Arabic Conversation Partner", "## Compensation\n\n- US$7.00 per hour of recorded audio if you live in Egypt",
                new Pay(new BigDecimal("7"), new BigDecimal("7"), "hour"));
        assertEquals("$7 per recorded hour", voice.payText());
        assertEquals("Egyptian Arabic", voice.language());
        assertFalse(read("You are paid weekly for the hours you work. Each task takes 20 minutes per task.").paidPerTask());
        assertFalse(read("Hours, scope and rate are set per project and sent to you in writing.").paidPerTask());
    }

    @Test
    void saysWhenThePayDependsOnTheCountry() {
        var japan = read("Japanese Conversation Partner", "- US$12.25 per hour of recorded audio in Japan\n- US$17.50 per hour of recorded audio in the United States",
                new Pay(new BigDecimal("12.25"), new BigDecimal("12.25"), "hour"));
        assertTrue(japan.payByPlace());
        assertEquals("US$12.25 per hour of recorded audio in Japan\nUS$17.50 per hour of recorded audio in the United States", japan.payNote());
        var home = read("Partner", "US$17.50 per hour of recorded audio in Canada\nUS$7.00 per hour of recorded audio if you live in Egypt",
                new Pay(new BigDecimal("17.5"), new BigDecimal("17.5"), "hour"));
        assertEquals("$7 per recorded hour", home.payText());
        assertFalse(read("We pay our experts over $90/hr. We're a team of 15 based in San Francisco.").payByPlace());
    }

    @Test
    void quotesWhoAListingLooksForAndWhoItDoesNotSuit() {
        var backend = read("""
                We're looking for backend engineers who have owned the security-critical parts of a production system.
                This isn't the right role if your work is mainly frontend, data, ML or DevOps.""");
        assertEquals("We're looking for backend engineers who have owned the security-critical parts of a production system.", backend.experienceNote());
        assertEquals("This isn't the right role if your work is mainly frontend, data, ML or DevOps.", backend.notForNote());
        assertNull(backend.years());
        assertNull(read("We are looking for people in three tracks:").experienceNote());
    }

    @Test
    void findsPayThatTheWebsiteLost() {
        var found = read("Interview", "We pay for your time. You earn $300 as a one-time payment for a research interview. There is a $50 referral bonus.", null);
        assertEquals("$300 for the project", found.payText());
        assertTrue(found.once());
        assertNull(read("Role", "Refer a friend and earn a $50 bonus. Pay is agreed later.", null).payText());
        assertEquals("Up to $125/hr", FactReader.read("Role", "", new Pay(null, new BigDecimal("125"), "hour"), List.of(), null, null, null).payText());
    }

    @Test
    void noticesPlacesThatLeaveEgyptOut() {
        for (String line : List.of("Only applicants based in Australia, Canada, Ireland, New Zealand, the United Kingdom, or the United States will be considered for this role.",
                "Location: Fully remote, U.S.-qualified lawyers only", "Remote, US-based, part-time with flexible weekly hours",
                "Eligibility to work in the U.S.", "Active license to practice law in the United States or Canada.", "Location: Spain, Remote")) {
            assertEquals(line, read(line).placeNote(), line);
        }
        for (String line : List.of("Location: Global, fully remote", "This project is currently available to candidates located outside the European Union.",
                "We are a US-based company working with leading AI labs.", "We're a team of 15 based in San Francisco.",
                "Candidates must be based in Egypt, Jordan or the United Kingdom.", "Remote opportunity open to qualified physicians worldwide")) {
            assertNull(read(line).placeNote(), line);
        }
    }

    @Test
    void quotesTheExperienceInsteadOfSummarisingIt() {
        var facts = read("- 3+ years of hands-on clinical experience preferred, practising within the past 2 years.\n- You are at least 18 years old.");
        assertEquals(3, facts.years());
        assertEquals("3+ years of hands-on clinical experience preferred, practising within the past 2 years.", facts.experienceNote());
        assertNull(read("You are at least 18 years old. No prior AI experience is needed.").experienceNote());
        assertTrue(read("No prior experience is required, we train you.").beginner());
    }

    @Test
    void separatesShortWorkAndGeneralRegistration() {
        assertTrue(read("Photographer", "A one-time payment of $750 will be issued.", null).once());
        assertFalse(read("Complete a one-time onboarding task. This is ongoing work, 20 hours per week.").once());
        assertTrue(FactReader.read("Role", "", null, List.of("English", "Polish"), null, null, "https://dashboard.example.org/sign-up?referrer=x").signUp());
        assertFalse(FactReader.read("Role", "", null, List.of(), null, null, "https://example.org/invite/6869?job=17").signUp());
        assertNull(FactReader.read("Frontend Engineer", "Polished user interfaces.", null, List.of("Polish"), null, null, null).language());
    }
}
