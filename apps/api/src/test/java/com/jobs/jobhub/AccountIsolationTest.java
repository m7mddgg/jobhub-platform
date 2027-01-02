package com.jobs.jobhub;

import com.jobs.jobhub.controller.AdminController;
import com.jobs.jobhub.enums.JobType;
import com.jobs.jobhub.enums.Role;
import com.jobs.jobhub.listing.JobReports;
import com.jobs.jobhub.listing.SourceCopies;
import com.jobs.jobhub.model.Job;
import com.jobs.jobhub.model.PasswordReset;
import com.jobs.jobhub.model.PendingAccount;
import com.jobs.jobhub.repository.JobRepository;
import com.jobs.jobhub.repository.PasswordResetRepository;
import com.jobs.jobhub.repository.PendingAccountRepository;
import com.jobs.jobhub.repository.SavedJobRepository;
import com.jobs.jobhub.repository.SentEmailRepository;
import com.jobs.jobhub.repository.UserRepository;
import com.jobs.jobhub.model.SavedJob;
import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.model.SentEmail;
import com.jobs.jobhub.service.AccountMail;
import com.jobs.jobhub.service.EmailQuota;
import com.jobs.jobhub.service.RemoteJobService;
import com.jobs.jobhub.source.ExternalJob;
import com.jobs.jobhub.source.Facts;
import com.jobs.jobhub.service.SessionService;
import com.jobs.jobhub.service.SocialClient;
import com.jobs.jobhub.service.SocialClient.Person;
import com.jobs.jobhub.service.SocialProvider;
import com.jobs.jobhub.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AccountIsolationTest {
    private static final String PASSWORD = "JobHub-test-Password-8";
    private static final String PROFILE = "/users/me";
    private static final String CV = PROFILE + "/cv";
    private static final String JOBS = "/jobs";
    private static final String MINE = "/applications/me";
    private static final String APPLY = "/applications";
    private static final String SAVED = "/saved-jobs";

    @Autowired ObjectMapper json;
    @Autowired JobRepository jobs;
    @Autowired UserRepository users;
    @Autowired PasswordResetRepository resets;
    @Autowired PendingAccountRepository pending;
    @Autowired UserService accounts;
    @Autowired SessionService sessions;
    @Autowired SavedJobRepository savedJobs;
    @Autowired SentEmailRepository sentEmails;
    @Autowired EmailQuota quota;
    @Autowired JobReports reports;
    @Autowired SourceCopies copies;
    @Autowired AdminController adminPage;
    @MockitoBean RemoteJobService remotive;
    @MockitoBean AccountMail mail;
    @MockitoBean SocialClient social;
    @MockitoBean com.jobs.jobhub.assistant.AssistantService assistant;
    @Autowired com.jobs.jobhub.service.PublicIds publicIds;
    @LocalServerPort int port;

    @Test
    void registrationLoginSessionAndLogout() throws Exception {
        var client = new Browser();
        String email = "member@example.org";
        client.get(PROFILE, 401);
        client.get(MINE, 401);
        client.register(email);
        client.post("/auth/register", registration("MEMBER@example.org"), 409);
        client.post("/auth/login", Map.of("email", email, "password", "incorrect-password"), 401);
        client.get(PROFILE, 401);

        int id = client.login(email);
        var session = client.get("/auth/session", 200);
        assertFalse(session.get("user").has("id"));
        assertEquals(email, session.at("/user/email").asString());
        assertFalse(session.get("user").has("password"));
        assertTrue(session.has("expiresAt"));
        assertEquals(id, idOf(client));
        client.post("/auth/logout", Map.of(), 204);
        client.get(PROFILE, 401);
        client.get(MINE, 401);
    }

    @Test
    void stopsPasswordGuessingAndRefusesHugeOrUnstorableInput() throws Exception {
        var client = new Browser();
        String email = "guessed@example.org";
        client.join(email);
        client.write("PUT", PROFILE, Map.of("firstName", "a\u0000b", "lastName", "Example", "phone", "01001234567"), 400);
        client.post("/auth/login", Map.of("email", email, "password", "A".repeat(300_000)), 400);
        for (int i = 0; i < 10; i++) {
            client.post("/auth/login", Map.of("email", email, "password", "wrong-password"), 401);
        }
        client.post("/auth/login", Map.of("email", email, "password", PASSWORD), 429);
        client.get(PROFILE, 200);
    }

    private String emailedLink(Browser client, String email) throws Exception {
        var token = org.mockito.ArgumentCaptor.forClass(String.class);
        clearInvocations(mail);
        client.post("/auth/forgot-password", Map.of("email", email.toUpperCase(Locale.ROOT)), 204);
        verify(mail, timeout(5000)).sendReset(eq(email), token.capture());
        return token.getValue();
    }

    private Map<String, String> newPassword(String token) {
        return Map.of("token", token, "password", "A-new-Password-9");
    }

    @Test
    void anEmailedLinkSetsANewPasswordOnceAndSignsOutEveryBrowser() throws Exception {
        String email = "forgot@example.org";
        var thief = new Browser();
        thief.join(email);
        var other = new Browser();
        other.join("not-forgot@example.org");
        when(mail.enabled()).thenReturn(true);
        var owner = new Browser();
        for (int i = 0; i < 10; i++) {
            owner.post("/auth/login", Map.of("email", email, "password", "wrong-password"), 401);
        }
        owner.post("/auth/login", Map.of("email", email, "password", PASSWORD), 429);

        String older = emailedLink(owner, email);
        String token = emailedLink(owner, email);
        assertTrue(resets.findById(token).isEmpty(), "The emailed code itself must not be stored");
        owner.post("/auth/reset-password", Map.of("token", token, "password", "short"), 400);
        owner.post("/auth/reset-password", Map.of("token", token, "password", "\u0639".repeat(40)), 400);
        owner.send("POST", "/auth/reset-password", newPassword(token), false, 403);
        owner.post("/auth/reset-password", newPassword(token.substring(1)), 410);
        thief.get(PROFILE, 200);

        owner.post("/auth/reset-password", newPassword(token), 204);
        thief.get(PROFILE, 401);
        other.get(PROFILE, 200);
        owner.post("/auth/reset-password", newPassword(token), 410);
        owner.post("/auth/reset-password", newPassword(older), 410);
        owner.post("/auth/login", Map.of("email", email, "password", PASSWORD), 401);
        owner.post("/auth/login", Map.of("email", email, "password", "A-new-Password-9"), 200);
    }

    // Opens the button's address and returns where the visitor lands after the provider sends them back.
    private String signInWith(Browser client, SocialProvider provider, Person person) throws Exception {
        return signInWith(client, provider, person, "");
    }

    private String signInWith(Browser client, SocialProvider provider, Person person, String query) throws Exception {
        var state = org.mockito.ArgumentCaptor.forClass(String.class);
        clearInvocations(social);
        when(social.enabled(provider)).thenReturn(true);
        when(social.signInAddress(eq(provider), anyString(), anyString())).thenReturn("https://provider.example.org/");
        when(social.person(eq(provider), eq("one-time"), anyString())).thenReturn(person);
        client.send("GET", "/auth/social/" + provider + query, null, false, 302);
        verify(social).signInAddress(eq(provider), state.capture(), anyString());
        return landing(client, "/auth/social/" + provider + "/callback?code=one-time&state=" + state.getValue());
    }

    private String landing(Browser client, String path) throws Exception {
        return client.send("GET", path, null, false, 302).headers().firstValue("location").orElseThrow()
                .replace("http://localhost:4200", "");
    }

    @Test
    void googleAndLinkedInFillInANewAccountAndOpenTheSameOneLater() throws Exception {
        var client = new Browser();
        var person = new Person("g-1", "Social@Example.org", true, "Titi", "Example");
        // The sign-in page never makes an account.
        assertEquals("/register?notice=unknown", signInWith(client, SocialProvider.google, person));
        client.get(PROFILE, 401);
        assertTrue(users.findAccounts("social@example.org").isEmpty());
        assertEquals("/profile?welcome=google", signInWith(client, SocialProvider.google, person, "?new=true"));
        var profile = client.get(PROFILE, 200);
        assertEquals("Titi", profile.get("firstName").asString());
        assertEquals("social@example.org", profile.get("email").asString());
        assertEquals("USER", profile.get("role").asString());
        int id = idOf(client);

        var again = new Browser();
        var renamed = new Person("g-1", "new-address@example.org", true, "Other", "Name");
        assertEquals("/jobs", signInWith(again, SocialProvider.google, renamed));
        // Signing up again opens the account that is already there.
        assertEquals("/jobs", signInWith(new Browser(), SocialProvider.google, person, "?new=true"));
        assertEquals(id, idOf(again));
        var other = new Browser();
        assertEquals("/jobs", signInWith(other, SocialProvider.linkedin,
                new Person("l-1", "social@example.org", true, "Titi", "Example")));
        assertEquals(id, idOf(other));

        String email = "password-owner@example.org";
        when(mail.enabled()).thenReturn(true);
        var owner = new Browser();
        owner.post("/auth/confirm-email", Map.of("token", confirmation(owner, registration(email)), "password", PASSWORD), 200);
        int ownerId = idOf(owner);
        assertEquals("/jobs", signInWith(new Browser(), SocialProvider.google, new Person("g-2", email, true, "X", "Y")));
        assertEquals(ownerId, owner.login(email));
        assertEquals("Member", owner.get(PROFILE, 200).get("firstName").asString());
    }

    @Test
    void anAccountPreparedByAStrangerBelongsToTheOwnerOfTheEmailAfterGoogleSignIn() throws Exception {
        String email = "prepared@example.org";
        var stranger = new Browser();
        int id = stranger.join(email);
        var owner = new Browser();
        assertEquals("/jobs", signInWith(owner, SocialProvider.google, new Person("g-3", email, true, "X", "Y")));
        assertEquals(id, idOf(owner));
        stranger.get(PROFILE, 401);
        stranger.post("/auth/login", Map.of("email", email, "password", PASSWORD), 401);
        // Later sign-ins change nothing.
        assertEquals("/jobs", signInWith(new Browser(), SocialProvider.google, new Person("g-3", email, true, "X", "Y")));
        owner.get(PROFILE, 200);
    }

    @Test
    void aPasswordChangeAlsoStopsASignInThatWasAlreadyBeingChecked() throws Exception {
        String email = "racing@example.org";
        new Browser().join(email);
        var checked = accounts.authenticate(email, PASSWORD);
        var user = users.findAccounts(email).get(0);
        user.setPassword("changed meanwhile");
        users.saveAndFlush(user);
        assertThrows(ResponseStatusException.class, () -> sessions.start(checked));
    }

    @Test
    void socialSignInNeedsAConfirmedEmailAndTheBrowserThatStartedIt() throws Exception {
        String email = "target@example.org";
        new Browser().join(email);
        for (var person : List.of(new Person("l-9", email, false, "A", "B"), new Person("l-9", "", true, "A", "B"),
                new Person("l-9", email + ",x@example.org", true, "A", "B"),
                new Person("l-9", "\u212Aelvin@example.org", true, "A", "B"))) {
            var thief = new Browser();
            assertEquals("/login?notice=email", signInWith(thief, SocialProvider.linkedin, person));
            thief.get(PROFILE, 401);
        }
        var client = new Browser();
        when(social.enabled(SocialProvider.google)).thenReturn(true);
        when(social.signInAddress(any(), anyString(), anyString())).thenReturn("https://provider.example.org/");
        clearInvocations(social);
        String callback = "/auth/social/google/callback?code=one-time&state=";
        assertEquals("/login?notice=failed", landing(client, callback + "guess"));
        assertEquals("/login?notice=failed", landing(client, callback));
        client.send("GET", "/auth/social/google", null, false, 302);
        assertEquals("/login?notice=failed", landing(client, callback + "guess"));
        verify(social, never()).person(any(), anyString(), anyString());
        client.get(PROFILE, 401);

        when(social.enabled(SocialProvider.google)).thenReturn(false);
        assertEquals("/login?notice=failed", landing(client, "/auth/social/google"));
        client.get("/auth/social/other", 400);
    }

    @Test
    void readingDoesNotBreakAWriteAndASignInReplacesTheWriteToken() throws Exception {
        var client = new Browser();
        client.register("token@example.org");
        String before = client.writeToken();
        client.login("token@example.org");
        String after = client.writeToken();
        assertNotEquals(before, after);
        client.get(PROFILE, 200);
        assertEquals(after, client.writeToken());
    }

    @Test
    void aGuestGetsOneAnswerFromTheAssistantAndAMemberCanGoOn() throws Exception {
        var question = Map.of("visitor", true, "text", "I know Java", "jobs", List.of());
        var reply = Map.of("visitor", false, "text", "Here is one", "jobs", List.of());
        var first = Map.of("messages", List.of(question));
        var second = Map.of("messages", List.of(question, reply, question));
        when(assistant.enabled()).thenReturn(true);
        when(assistant.answer(any(), org.mockito.ArgumentMatchers.anyBoolean())).thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE)).thenReturn(List.of());

        var guest = new Browser();
        guest.post("/assistant", second, 401);
        // A failed answer does not use up the message.
        guest.post("/assistant", first, 503);
        guest.post("/assistant", first, 200);
        guest.post("/assistant", first, 401);
        guest.join("chatting@example.org");
        guest.post("/assistant", second, 200);
        guest.post("/assistant", second, 200);
        guest.post("/auth/logout", Map.of(), 204);
        guest.post("/assistant", first, 401);

        // Clearing the cookies helps only a few times.
        for (int i = 0; i < 10; i++) new Browser("shared").post("/assistant", first, 200);
        new Browser("shared").post("/assistant", first, 401);
    }

    private int idOf(Browser client) throws Exception {
        return users.findAccounts(client.get(PROFILE, 200).get("email").asString()).get(0).getId();
    }

    private String member(int id) {
        return publicIds.of(com.jobs.jobhub.service.PublicIds.Kind.MEMBER, id);
    }

    private String confirmation(Browser client, Map<String, Object> form) throws Exception {
        var token = org.mockito.ArgumentCaptor.forClass(String.class);
        clearInvocations(mail);
        client.post("/auth/register", form, 202);
        verify(mail).sendConfirmation(eq(form.get("email").toString().toLowerCase(Locale.ROOT)), token.capture());
        return token.getValue();
    }

    @Test
    void anAccountExistsOnlyAfterItsEmailedLinkIsOpened() throws Exception {
        when(mail.enabled()).thenReturn(true);
        String email = "confirmed@example.org";
        var stranger = new Browser();
        var owner = new Browser();
        var fake = new HashMap<>(registration(email));
        fake.put("password", "stranger-Password-1");
        String strangersLink = confirmation(stranger, fake);
        String link = confirmation(owner, registration("Confirmed@Example.org"));
        assertTrue(pending.findById(link).isEmpty(), "The emailed code itself must not be stored");
        owner.post("/auth/login", Map.of("email", email, "password", PASSWORD), 401);
        assertTrue(users.findAccounts(email).isEmpty());

        var answer = Map.of("token", link, "password", PASSWORD);
        owner.send("POST", "/auth/confirm-email", answer, false, 403);
        owner.post("/auth/confirm-email", Map.of("token", link), 400);
        owner.post("/auth/confirm-email", Map.of("token", link.substring(1), "password", PASSWORD), 410);
        // Clicking the link of a stranger's sign-up is not enough. Only the stranger knows its password.
        owner.post("/auth/confirm-email", Map.of("token", strangersLink, "password", PASSWORD), 401);
        assertTrue(users.findAccounts(email).isEmpty());
        owner.post("/auth/confirm-email", answer, 200);
        assertEquals(email, owner.get(PROFILE, 200).get("email").asString());
        owner.post("/auth/confirm-email", answer, 410);
        stranger.post("/auth/confirm-email", Map.of("token", strangersLink, "password", "stranger-Password-1"), 410);
        stranger.post("/auth/login", Map.of("email", email, "password", "stranger-Password-1"), 401);
        owner.login(email);
        assertEquals("Member", owner.get(PROFILE, 200).get("firstName").asString());
        assertEquals("Member", owner.get(PROFILE, 200).get("firstName").asString());
    }

    @Test
    void signUpDoesNotShowWhoHasAnAccountAndRefusesTemporaryAddresses() throws Exception {
        String email = "known@example.org";
        var owner = new Browser();
        int id = owner.join(email);
        when(mail.enabled()).thenReturn(true);
        var stranger = new Browser();
        var token = org.mockito.ArgumentCaptor.forClass(String.class);
        clearInvocations(mail);
        // The same answer as for a new address. The owner gets a link that sets a new password.
        stranger.post("/auth/register", registration("KNOWN@example.org"), 202);
        verify(mail).sendReset(eq(email), token.capture());
        verify(mail, never()).sendConfirmation(anyString(), anyString());
        assertTrue(pending.findAll().stream().noneMatch(row -> row.getEmail().equals(email)));
        owner.login(email);
        owner.post("/auth/reset-password", Map.of("token", token.getValue(), "password", "A-new-Password-9"), 204);
        var login = Map.of("email", email, "password", "A-new-Password-9");
        owner.post("/auth/login", login, 200);
        assertEquals(id, idOf(owner));

        doThrow(new IllegalStateException()).when(mail).sendReset(eq(email), anyString());
        stranger.post("/auth/register", registration(email), 503);
        stranger.post("/auth/register", registration(email), 503);
        stranger.post("/auth/register", registration(email), 429);

        clearInvocations(mail);
        for (String address : List.of("a@guerrillamailblock.com", "a@Mailinator.com", "a@inbox.mailinator.com")) {
            stranger.post("/auth/register", registration(address), 422);
        }
        verify(mail, never()).sendConfirmation(anyString(), anyString());
    }

    @Test
    void signUpReportsAFailedEmailAndRefusesOldLinksAndRepeatedEmails() throws Exception {
        when(mail.enabled()).thenReturn(true);
        String email = "unlucky@example.org";
        var client = new Browser();
        doThrow(new IllegalStateException()).when(mail).sendConfirmation(eq(email), anyString());
        client.post("/auth/register", registration(email), 503);
        assertTrue(pending.findAll().stream().noneMatch(row -> row.getEmail().equals(email)));

        doNothing().when(mail).sendConfirmation(eq(email), anyString());
        String link = confirmation(client, registration(email));
        var row = pending.findAll().stream().filter(found -> found.getEmail().equals(email)).findFirst().orElseThrow();
        assertFalse(row.getPassword().contains(PASSWORD));
        pending.save(new PendingAccount(row.getTokenHash(), email, row.getPassword(), row.getDetails(),
                Instant.now().minusSeconds(1)));
        client.post("/auth/confirm-email", Map.of("token", link, "password", PASSWORD), 410);
        String next = confirmation(client, registration(email));
        for (int i = 0; i < 10; i++) {
            client.post("/auth/confirm-email", Map.of("token", next, "password", "guess-" + i), 401);
        }
        client.post("/auth/confirm-email", Map.of("token", next, "password", PASSWORD), 429);
        client.post("/auth/register", registration(email), 429);
    }

    @Test
    void expiredLinksFailAndUnknownAddressesGetTheSameAnswerWithoutAnEmail() throws Exception {
        String email = "late@example.org";
        var client = new Browser();
        client.join(email);
        when(mail.enabled()).thenReturn(true);
        String token = emailedLink(client, email);
        var row = resets.findAll().stream().max(java.util.Comparator.comparing(PasswordReset::getExpiresAt)).orElseThrow();
        resets.save(new PasswordReset(row.getTokenHash(), row.getUserId(), Instant.now().minusSeconds(1)));
        client.post("/auth/reset-password", newPassword(token), 410);

        clearInvocations(mail);
        client.post("/auth/forgot-password", Map.of("email", "nobody@example.org"), 204);
        client.post("/auth/forgot-password", Map.of("email", "not an email"), 400);
        // One worker sends in order, so this email leaving proves that the unknown address was already handled.
        client.post("/auth/forgot-password", Map.of("email", email), 204);
        verify(mail, timeout(5000)).sendReset(eq(email), anyString());
        verify(mail, never()).sendReset(eq("nobody@example.org"), anyString());
        client.post("/auth/forgot-password", Map.of("email", email), 204);
        client.post("/auth/forgot-password", Map.of("email", email), 429);
        client.post("/auth/forgot-password", Map.of("email", "nobody@example.org"), 204);

        when(mail.enabled()).thenReturn(false);
        client.post("/auth/forgot-password", Map.of("email", "other@example.org"), 503);
    }

    @Test
    void profilesAndResumesRemainPrivateToTheirOwner() throws Exception {
        var first = new Browser();
        var second = new Browser();
        int firstId = first.join("owner@example.org");
        int secondId = second.join("other@example.org");
        assertNotEquals(firstId, secondId);

        Map<String, Object> changes = Map.of("firstName", "Ada", "lastName", "Example", "phone", "01001234567", "skills", "Java");
        first.write("PUT", PROFILE, changes, 200);
        first.write("PUT", PROFILE, Map.of("firstName", "Ada", "lastName", "Example"), 400);
        var owner = first.get(PROFILE, 200);
        assertEquals("Ada", owner.get("firstName").asString());
        assertEquals("Java", owner.get("skills").asString());
        assertEquals("01001234567", owner.get("phone").asString());
        assertFalse(owner.has("password"));
        second.get("/users/" + firstId, 403, 404);
        second.write("PUT", "/users/" + firstId, changes, 403, 404);
        second.write("PUT", PROFILE, Map.of("id", firstId, "role", "ADMIN", "email", "owner@example.org",
                "firstName", "Mary", "lastName", "Example"), 200, 400, 403);
        var other = second.get(PROFILE, 200);
        assertFalse(other.has("id"));
        assertEquals(secondId, idOf(second));
        assertEquals("other@example.org", other.get("email").asString());
        assertEquals("USER", other.get("role").asString());
        assertEquals("Ada", first.get(PROFILE, 200).get("firstName").asString());

        byte[] one = "%PDF-1.4\n% Resume A\n%%EOF\n".getBytes(UTF_8);
        byte[] two = "%PDF-1.4\n% Resume B\n%%EOF\n".getBytes(UTF_8);
        first.send("PUT", CV, one, true, 200, 204);
        second.get(CV, 404);
        second.send("PUT", CV, two, true, 200, 204);
        assertArrayEquals(one, first.send("GET", CV, null, false, 200).body());
        assertArrayEquals(two, second.send("GET", CV, null, false, 200).body());
    }

    @Test
    void applicationsAreScopedToTheSessionIncludingPaginationAndDuplicateChecks() throws Exception {
        var first = new Browser();
        var second = new Browser();
        int firstId = first.join("first@example.org");
        int secondId = second.join("second@example.org");
        int job = createJob("Developer");
        int otherJob = createJob("Designer");

        first.post(APPLY, Map.of("jobId", job), 200, 201);
        first.post(APPLY, Map.of("jobId", job), 409);
        assertEquals(0, second.get(MINE, 200).size());
        second.get("/applications/user/" + firstId, 403, 404);
        second.get("/applications/user/" + firstId + "/page", 403, 404);
        var firstApplication = first.get(MINE, 200).get(0);
        int applicationId = firstApplication.get("id").intValue();

        var attempt = second.send("POST", APPLY, Map.of("jobId", otherJob, "userId", firstId,
                "id", applicationId, "status", "ACCEPTED"), true, 200, 201, 400, 403);
        if (attempt.statusCode() >= 400) {
            second.post(APPLY, Map.of("jobId", otherJob), 200, 201);
        }
        var secondPage = second.get(MINE + "/page", 200).get("content");
        assertEquals(1, secondPage.size());
        var entry = secondPage.get(0);
        assertEquals(otherJob, entry.get("jobId").intValue());
        assertNotEquals(applicationId, entry.get("id").intValue());
        assertEquals("PENDING", entry.get("status").asString());
        assertFalse(entry.has("userId"));
        second.get("/applications/job/" + job, 403);
        second.write("PATCH", APPLY + "/" + applicationId, Map.of("status", "ACCEPTED"), 403);
        second.post("/jobs", Map.of("title", "Test"), 403);
        second.post(APPLY, Map.of("jobId", job), 200, 201);
        assertEquals(2, second.get(MINE, 200).size());
        var remaining = first.get(MINE, 200);
        assertEquals(1, remaining.size());
        assertEquals(firstApplication, remaining.get(0));
    }

    @Test
    void registrationCannotGrantAdminAndSessionWritesRequireCsrf() throws Exception {
        var client = new Browser();
        String email = "limited@example.org";
        var fields = new java.util.HashMap<>(registration(email));
        fields.put("role", "ADMIN");
        fields.put("id", 505050);
        if (client.send("POST", "/auth/register", fields, true, 201, 400, 403).statusCode() != 201) {
            client.register(email);
        }
        assertNotEquals(505050, client.login(email));
        client.send("PUT", PROFILE, Map.of("firstName", "Updated", "lastName", "Test"), false, 403);
        assertEquals("Member", client.get(PROFILE, 200).get("firstName").asString());
        client.post("/jobs", Map.of(), 403);
    }

    @Test
    void logoutRevokesTheSessionAndStaleTabsCannotWriteToOtherAccounts() throws Exception {
        var browser = new Browser();
        browser.join("tab@example.org");
        var cookie = browser.cookies.getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals(SessionService.COOKIE)).findFirst().orElseThrow();
        assertTrue(cookie.isHttpOnly());
        String session = browser.get("/auth/session", 200).get("sessionId").asString();
        browser.post("/auth/logout", Map.of(), 204);
        // Restoring a logged-out cookie must not restore access to the account.
        browser.cookies.getCookieStore().add(URI.create("http://localhost:" + port), (HttpCookie) cookie.clone());
        browser.get(PROFILE, 401);
        browser.join("different@example.org");
        var stale = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/users/me"))
                .header("X-JobHub-Session", session)
                .header("X-XSRF-TOKEN", browser.get("/auth/csrf", 200).get("token").asString())
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{\"firstName\":\"Stale\",\"lastName\":\"Edit\"}"))
                .build();
        assertEquals(401, browser.http.send(stale, HttpResponse.BodyHandlers.discarding()).statusCode());
        assertEquals("Member", browser.get(PROFILE, 200).get("firstName").asString());
    }

    @Test
    void onlyCurrentDatabaseAdminsMayReviewApplications() throws Exception {
        var member = new Browser();
        int userId = member.join("reviewer@example.org");
        var reviewer = users.findById(userId).orElseThrow();
        var endpoint = "/applications/job/" + createJob("Role check");
        member.get(endpoint, 403);
        reviewer.setRole(Role.ADMIN);
        users.saveAndFlush(reviewer);
        member.get(endpoint, 200);
        reviewer.setRole(Role.USER);
        users.saveAndFlush(reviewer);
        member.get(endpoint, 403);
    }

    @Test
    void jobPublicationApplicationReviewAndRemovalStayInSync() throws Exception {
        var admin = administrator("publishing-admin@example.org");
        var member = new Browser();
        int userId = member.join("applicant@example.org");
        var form = jobForm();
        var created = json.readTree(admin.send("POST", JOBS, form, true, 201).body());
        int jobId = created.get("id").intValue();
        String jobPath = JOBS + "/" + jobId;
        String applicants = APPLY + "/job/" + jobId;

        form.put("id", jobId);
        form.put("title", "Senior developer");
        admin.write("PUT", jobPath, form, 200);
        admin.write("PATCH", jobPath, Map.of("location", "Cairo"), 200);
        var listings = member.get(JOBS, 200);
        assertTrue(listings.isArray());
        JsonNode listing = null;
        for (var job : listings) {
            if (job.get("id").intValue() == jobId) listing = job;
        }
        assertNotNull(listing);
        assertEquals("Senior developer", listing.get("title").asString());
        assertEquals("Cairo", listing.get("location").asString());
        assertEquals("FULL_TIME", listing.get("jobType").asString());

        member.write("PUT", SAVED + "/JobHub/" + jobId, null, 200);
        member.post(APPLY, Map.of("jobId", jobId), 201);
        var rows = admin.get(applicants, 200);
        assertEquals(1, rows.size());
        assertFalse(rows.get(0).has("userId"));
        assertEquals(jobId, rows.at("/0/jobId").intValue());
        assertEquals("PENDING", rows.at("/0/status").asString());
        int applicationId = rows.at("/0/id").intValue();
        for (String status : List.of("ACCEPTED", "REJECTED")) {
            admin.write("PATCH", APPLY + "/" + applicationId, Map.of("status", status), 200);
            assertEquals(status, admin.get(applicants, 200).at("/0/status").asString());
            var history = member.get(MINE, 200);
            assertEquals(1, history.size());
            assertEquals(applicationId, history.at("/0/id").intValue());
            assertEquals("Senior developer", history.at("/0/jobTitle").asString());
            assertEquals(status, history.at("/0/status").asString());
        }

        admin.write("DELETE", jobPath, null, 204);
        member.post(APPLY, Map.of("jobId", jobId), 404);
        var history = member.get(MINE, 200);
        assertEquals(applicationId, history.at("/0/id").intValue());
        assertEquals("Senior developer", history.at("/0/jobTitle").asString());
        assertEquals("Example", history.at("/0/company").asString());
        assertEquals("REJECTED", history.at("/0/status").asString());
        var saved = member.get(SAVED, 200);
        assertTrue(saved.at("/0/unavailable").booleanValue());
        assertEquals("Senior developer", saved.at("/0/job/title").asString());
        admin.write("PUT", jobPath, form, 404);
        admin.write("PATCH", jobPath, Map.of("title", "Missing"), 404);
        admin.write("DELETE", jobPath, null, 404);
    }

    @Test
    void membersCannotModifyListingsAndServerAssignsJobMetadata() throws Exception {
        var admin = administrator("jobs-admin@example.org");
        var member = new Browser();
        member.join("jobs-reader@example.org");
        int existingId = createJob("Original");
        String path = JOBS + "/" + existingId;
        var form = jobForm();
        member.post(JOBS, form, 403);
        member.write("PUT", path, form, 403);
        member.write("PATCH", path, Map.of("company", "Other"), 403);
        member.write("DELETE", path, null, 403);
        admin.send("POST", JOBS, form, false, 403);
        form.put("id", existingId);
        form.put("createdAt", "2001-01-01T00:00:00");
        var result = json.readTree(admin.send("POST", JOBS, form, true, 201).body());
        assertNotEquals(existingId, result.get("id").intValue());
        assertFalse(result.get("createdAt").asString().startsWith("2001-"));
        assertEquals("Original", jobs.findById(existingId).orElseThrow().getTitle());
    }

    @Test
    void invalidListingsAreRejectedBeforeChangingStoredJobs() throws Exception {
        var admin = administrator("validation-admin@example.org");
        int jobId = createJob("Original");
        String path = JOBS + "/" + jobId;
        long originalCount = jobs.count();
        for (String required : List.of("title", "company", "description", "jobType")) {
            var form = jobForm();
            form.remove(required);
            admin.post(JOBS, form, 400);
            admin.write("PUT", path, form, 400);
        }
        for (var invalid : List.of(
                Map.entry("title", "   "), Map.entry("title", "x".repeat(151)),
                Map.entry("company", "x".repeat(151)), Map.entry("location", "x".repeat(151)),
                Map.entry("description", "x".repeat(2001)), Map.entry("requiredSkills", "x".repeat(501)),
                Map.entry("jobType", "UNKNOWN"), Map.entry("salary", -1),
                Map.entry("salary", 1.234), Map.entry("salary", 10_000_000_000L))) {
            var form = jobForm();
            form.put(invalid.getKey(), invalid.getValue());
            admin.post(JOBS, form, 400);
            admin.write("PATCH", path, Map.of(invalid.getKey(), invalid.getValue()), 400);
        }
        assertEquals(originalCount, jobs.count());
        assertEquals("Original", jobs.findById(jobId).orElseThrow().getTitle());
    }

    @Test
    void invalidRegistrationAndInvalidPdfDoNotCreateRecords() throws Exception {
        var browser = new Browser();
        var form = new java.util.HashMap<>(registration("validation@example.org"));
        form.put("password", "short");
        browser.post("/auth/register", form, 400);
        form.put("password", "ع".repeat(37));
        browser.post("/auth/register", form, 400);
        form.put("password", PASSWORD);
        for (String phone : List.of("", "   ", "12345", "call me", "01001234567\n", "<b>01001234567</b>", "٠١٠٠١٢٣٤٥٦٧")) {
            form.put("phone", phone);
            browser.post("/auth/register", form, 400);
        }
        form.remove("phone");
        browser.post("/auth/register", form, 400);
        browser.join("validation@example.org");
        browser.send("PUT", CV, "not a PDF".getBytes(UTF_8), true, 400);
        browser.send("PUT", CV, new byte[2097153], true, 413);
        browser.get(CV, 404);
    }

    @Test
    void savedJobsArePrivateIdempotentAndSurviveSignOut() throws Exception {
        var first = new Browser();
        var second = new Browser();
        String email = "saver@example.org";
        int firstId = first.join(email);
        second.join("other-saver@example.org");
        String path = SAVED + "/JobHub/" + createJob("Engineer");

        first.write("PUT", path, null, 200);
        var saved = first.get(SAVED, 200);
        assertTrue(saved.isArray());
        assertEquals(1, saved.size());
        assertEquals("Engineer", saved.at("/0/job/title").asString());
        first.write("PUT", path, null, 200);
        assertEquals(saved, first.get(SAVED, 200));
        assertEquals(0, first.get(MINE, 200).size());

        assertEquals(0, second.get(SAVED + "?userId=" + firstId, 200).size());
        second.write("DELETE", path + "?userId=" + firstId, null, 204);
        assertEquals(saved, first.get(SAVED, 200));
        second.write("PUT", path, Map.of("userId", firstId, "title", "Client supplied"), 200);
        assertEquals("Engineer", second.get(SAVED, 200).at("/0/job/title").asString());

        first.post("/auth/logout", Map.of(), 204);
        first.get(SAVED, 401);
        first.login(email);
        assertEquals(saved, first.get(SAVED, 200));
        first.write("DELETE", path, null, 204);
        first.write("DELETE", path, null, 204);
        assertEquals(0, first.get(SAVED, 200).size());
        assertEquals(1, second.get(SAVED, 200).size());
    }

    @Test
    void savedJobsKeepSourcesSeparateAndRetainTrustedDetailsDuringAnOutage() throws Exception {
        var member = new Browser();
        member.join("remote-saver@example.org");
        int id = createJob("Local position");
        var remote = new ExternalJob(Source.Remotive, id, "Remote position", "Remote employer",
                "contract", "Anywhere", "$60k", "Design", List.of("UX", "Figma"),
                "https://remotive.com/remote-jobs/design/" + id, null, Instant.parse("2026-12-30T10:00:00Z"));
        when(remotive.getFeed()).thenReturn(new RemoteJobService.Feed(List.of(remote), Instant.now(), false, List.of()))
                .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE));
        String external = SAVED + "/Remotive/" + id;
        member.write("PUT", SAVED + "/JobHub/" + id, null, 200);
        var response = member.send("PUT", external, Map.of("title", "Untrusted",
                "url", "https://example.org/other"), true, 200);
        assertEquals(remote.url(), json.readTree(response.body()).at("/job/url").asString());
        member.write("PUT", external, null, 200);

        var saved = member.get(SAVED, 200);
        assertEquals(2, saved.size());
        assertEquals("Remotive", saved.at("/0/source").asString());
        assertEquals("JobHub", saved.at("/1/source").asString());
        assertEquals(id, saved.at("/0/job/id").intValue());
        assertEquals(id, saved.at("/1/job/id").intValue());
        assertEquals("Local position", saved.at("/1/job/title").asString());
        assertEquals(json.readTree(json.writeValueAsBytes(remote)), saved.at("/0/job"));
        assertFalse(Instant.parse(saved.at("/0/savedAt").asString())
                .isBefore(Instant.parse(saved.at("/1/savedAt").asString())));
        member.write("DELETE", external, null, 204);
        var remaining = member.get(SAVED, 200);
        assertEquals(1, remaining.size());
        assertEquals("JobHub", remaining.at("/0/source").asString());
        verify(remotive, times(1)).getFeed();
    }

    @Test
    void savedLocalJobsReflectChangesAndCanBeRemovedAfterTheListingIsDeleted() throws Exception {
        var member = new Browser();
        member.join("local-saver@example.org");
        int id = createJob("Original opening");
        String path = SAVED + "/JobHub/" + id;
        member.write("PUT", path, null, 200);
        var job = jobs.findById(id).orElseThrow();
        job.setTitle("Updated opening");
        jobs.saveAndFlush(job);
        var current = member.get(SAVED, 200).get(0);
        assertEquals("Updated opening", current.at("/job/title").asString());
        assertFalse(current.get("unavailable").booleanValue());
        jobs.deleteById(id);
        var removed = member.get(SAVED, 200).get(0);
        assertTrue(removed.get("unavailable").booleanValue());
        assertEquals(id, removed.at("/job/id").intValue());
        assertFalse(removed.at("/job/title").asString().isBlank());
        member.write("DELETE", path, null, 204);
        assertEquals(0, member.get(SAVED, 200).size());
    }

    @Test
    void savedSearchesBelongToOneMember() throws Exception {
        var owner = new Browser();
        String path = "/saved-searches";
        var form = Map.of("words", " react ", "source", "All", "egyptOnly", true, "minPay", 20, "kind", "");
        owner.get(path, 401);
        owner.post(path, form, 401);
        int id = owner.join("searcher@example.org");
        owner.post(path, form, 201);
        String search = owner.get(path, 200).at("/0/id").asString();
        owner.write("DELETE", path + "/1", null, 404);
        owner.write("DELETE", path + "/" + member(id), null, 404);
        owner.post(path, form, 201);
        assertEquals(1, owner.get(path, 200).size());
        assertEquals("react", owner.get(path, 200).at("/0/words").asString());
        owner.post(path, Map.of("words", "x".repeat(101), "source", "All", "egyptOnly", true, "minPay", 0, "kind", ""), 400);
        owner.post(path, Map.of("words", "", "source", "All", "egyptOnly", true, "minPay", 0, "kind", "other"), 400);
        for (int pay = 1; pay < 10; pay++) {
            owner.post(path, Map.of("words", "", "source", "All", "egyptOnly", false, "minPay", pay, "kind", "once"), 201);
        }
        owner.post(path, Map.of("words", "eleventh", "source", "All", "egyptOnly", false, "minPay", 0, "kind", ""), 409);

        var stranger = new Browser();
        stranger.join("other-searcher@example.org");
        assertEquals(0, stranger.get(path, 200).size());
        stranger.write("PUT", path + "/" + search + "/seen", null, 404);
        stranger.write("DELETE", path + "/" + search, null, 404);
        owner.write("PUT", path + "/" + search + "/seen", null, 200);
        owner.write("DELETE", path + "/" + search, null, 204);
        assertEquals(9, owner.get(path, 200).size());

        var admin = administrator("search-admin@example.org");
        admin.write("DELETE", "/admin/members/" + member(id), null, 204);
    }

    @Test
    void oneVisitorCannotAskForTheListAllTheTime() throws Exception {
        when(remotive.getFeed()).thenReturn(new RemoteJobService.Feed(List.of(), Instant.now(), false, List.of()));
        String copies = "Vercel-CDN-Cache-Control";
        var busy = new Browser();
        // An empty or incomplete list must not stay in the website's cache.
        assertTrue(busy.send("GET", "/jobs/external", null, false, 200).headers().firstValue(copies).isEmpty());
        var job = new ExternalJob(Source.Jobicy, 79, "Open role", "Studio", "contract", null, null, null, List.of(),
                "https://jobicy.com/jobs/79", "Short", null);
        when(remotive.getFeed()).thenReturn(new RemoteJobService.Feed(List.of(job), Instant.now(), false, List.of(Source.Remotive)));
        assertTrue(busy.send("GET", "/jobs/external", null, false, 200).headers().firstValue(copies).isEmpty());
        when(remotive.getFeed()).thenReturn(new RemoteJobService.Feed(List.of(job), Instant.now(), false, List.of()));
        var listed = busy.send("GET", "/jobs/external", null, false, 200).headers();
        assertTrue(listed.firstValue(copies).orElse("").startsWith("public, max-age=60"));
        assertTrue(listed.allValues("set-cookie").isEmpty(), "A shared copy must not hold anyone's cookie");
        when(remotive.getFeed()).thenReturn(new RemoteJobService.Feed(List.of(job), Instant.now().minusSeconds(900), false, List.of()));
        assertTrue(busy.send("GET", "/jobs/external", null, false, 200).headers().firstValue(copies).orElse("").startsWith("public, max-age=10,"));
        for (int i = 4; i < 60; i++) busy.get("/jobs/external", 200);
        busy.get("/jobs/external", 429);
        new Browser().get("/jobs/external", 200);
    }

    @Test
    void visitorsReportAListingOnceAndTheAdministratorDecides() throws Exception {
        var job = new ExternalJob(Source.Jobicy, 77, "Closed role", "Studio", "contract", null, null, null, List.of(),
                "https://jobicy.com/jobs/77", "Short", null).withFacts(null, "The whole text");
        when(remotive.find(Source.Jobicy, 77)).thenReturn(java.util.Optional.of(job));
        String path = "/jobs/external/Jobicy/77";
        var guest = new Browser();
        var details = guest.get(path, 200);
        assertEquals("The whole text", details.get("text").asString());
        assertTrue(details.get("job").path("text").isMissingNode());
        guest.get("/jobs/external/Jobicy/78", 404);
        guest.post(path + "/reports", Map.of("reason", "CLOSED"), 204);
        guest.post(path + "/reports", Map.of("reason", "SCAM"), 429);
        guest.post(path + "/reports", Map.of("reason", "OTHER"), 400);
        guest.send("POST", path + "/reports", Map.of("reason", "CLOSED"), false, 403);
        guest.get("/admin/reports", 401);

        var member = new Browser();
        int id = member.join("reports-admin@example.org");
        member.get("/admin/reports", 403);
        var user = users.findById(id).orElseThrow();
        user.setRole(Role.ADMIN);
        users.saveAndFlush(user);
        var report = member.get("/admin/reports", 200).get(0);
        assertEquals("Jobicy/77", report.get("id").asString());
        assertEquals(1, report.get("closed").intValue());
        assertEquals(0, reports.summary().closed().size());
        member.write("PUT", "/admin/reports/Jobicy/77?hidden=true", null, 204);
        assertEquals(Set.of("Jobicy/77"), reports.summary().hidden());
        member.write("PUT", "/admin/reports/Jobicy/1?hidden=true", null, 404);
        member.write("DELETE", "/admin/reports/Jobicy/77", null, 204);
        assertEquals(0, member.get("/admin/reports", 200).size());
        guest.get("/admin/actions", 401);
        var log = member.get("/admin/actions", 200);
        assertEquals("IGNORE_REPORTS", log.at("/0/action").asString());
        assertEquals("HIDE_PROJECT", log.at("/1/action").asString());
        assertEquals("Jobicy/77", log.at("/1/target").asString());
        assertFalse(log.get(1).has("adminId"));
        assertFalse(log.get(1).has("id"));
    }

    @Test
    void savedJobsRequireAuthenticationCsrfAndRealListings() throws Exception {
        var browser = new Browser();
        String path = SAVED + "/JobHub/" + createJob("Protected opening");
        browser.get(SAVED, 401);
        browser.write("PUT", path, null, 401);
        browser.write("DELETE", path, null, 401);
        int userId = browser.join("save-guard@example.org");
        browser.send("PUT", path, null, false, 403);
        browser.write("PUT", SAVED + "/Other/1", null, 400, 404);
        browser.write("PUT", SAVED + "/JobHub/0", null, 400, 404);
        browser.write("PUT", SAVED + "/JobHub/2147483647", null, 404);
        when(remotive.getFeed()).thenReturn(new RemoteJobService.Feed(List.of(), Instant.now(), false, List.of()))
                .thenReturn(new RemoteJobService.Feed(List.of(), Instant.now(), false, List.of(Source.Freelancer)))
                .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE));
        browser.write("PUT", SAVED + "/Remotive/789", null, 404);
        browser.write("PUT", SAVED + "/Freelancer/789", null, 503);
        browser.write("PUT", SAVED + "/Remotive/789", null, 503);
        assertEquals(0, browser.get(SAVED, 200).size());

        var admin = users.findById(userId).orElseThrow();
        admin.setRole(Role.ADMIN);
        users.saveAndFlush(admin);
        browser.write("PUT", path, null, 200);
        browser.send("DELETE", path, null, false, 403);
        assertEquals(1, browser.get(SAVED, 200).size());
    }

    @Test
    void onlyAdministratorsSeeMembersAndDeleteAccounts() throws Exception {
        when(mail.enabled()).thenReturn(false);
        var member = new Browser();
        String email = "leaving_member@example.org";
        int id = member.join(email);
        var other = new Browser();
        other.join("leavingXmember@example.org");
        for (String path : List.of("/admin/overview", "/admin/members", "/admin/members?search=a")) {
            new Browser().get(path, 401);
            member.get(path, 403);
        }
        member.write("DELETE", "/admin/members/" + member(id), null, 403);

        var admin = administrator("page-admin@example.org");
        int adminId = idOf(admin);
        var overview = admin.get("/admin/overview", 200);
        assertEquals(users.count(), overview.get("members").longValue());
        assertTrue(overview.get("newMembers").longValue() >= 3);
        assertEquals(80, overview.at("/signUpEmails/limit").intValue());

        // An underscore is a letter here, not a wildcard.
        var found = admin.get("/admin/members?search=LEAVING_member", 200);
        assertEquals(1, found.get("total").intValue());
        var row = found.at("/members/0");
        assertEquals(email, row.get("email").asString());
        assertEquals("Member Test", row.get("name").asString());
        assertFalse(row.get("joined").isNull());
        assertEquals(6, row.size(), "The list must not grow private fields");
        assertEquals(0, admin.get("/admin/members?search=%25%25", 200).get("total").intValue());
        admin.get("/admin/members?page=-1", 400);
        admin.get("/admin/members?search=" + "a".repeat(101), 400);

        // Fill every table that points to the account.
        member.send("PUT", CV, "%PDF-1.4 test".getBytes(UTF_8), true, 204);
        int job = createJob("Before leaving");
        member.post(APPLY, Map.of("jobId", job), 201);
        savedJobs.save(new SavedJob(id, Source.Remotive, 55, "{}"));
        assertEquals("/jobs", signInWith(new Browser(), SocialProvider.google, new Person("g-gone", email, true, "X", "Y")));
        resets.save(new PasswordReset("a".repeat(64), id, Instant.now().plusSeconds(60)));

        admin.send("DELETE", "/admin/members/" + member(id), null, false, 403);
        admin.write("DELETE", "/admin/members/" + member(adminId), null, 409);
        admin.write("DELETE", "/admin/members/" + member(999999), null, 404);
        admin.write("DELETE", "/admin/members/" + id, null, 404);
        // A sign-in from before the last ten minutes is not enough to delete an account.
        var old = Jwt.withTokenValue("old").header("alg", "HS256").subject("" + adminId).issuedAt(Instant.now().minusSeconds(660)).build();
        var refused = assertThrows(ResponseStatusException.class, () -> adminPage.delete(member(id), old));
        assertEquals(HttpStatus.FORBIDDEN, refused.getStatusCode());
        assertTrue(users.findById(id).isPresent());
        admin.write("DELETE", "/admin/members/" + member(id), null, 204);
        assertEquals("DELETE_ACCOUNT", admin.get("/admin/actions", 200).at("/0/action").asString());
        assertEquals("", admin.get("/admin/actions", 200).at("/0/target").asString());
        assertTrue(users.findById(id).isEmpty());
        member.get(PROFILE, 401);
        member.post("/auth/login", Map.of("email", email, "password", PASSWORD), 401);
        other.get(PROFILE, 200);
        assertNotEquals(id, new Browser().join(email));
    }

    @Test
    void keepsTheWholeProjectsOfEachWebsite() {
        var facts = new Facts(new BigDecimal("7.50"), BigDecimal.TEN, "USD", "hour", true, null, false, null, 2, true, "asks", null, null,
                "Arabic", null, null, false, true);
        Instant time = Instant.parse("2026-12-01T12:00:00.123456Z");
        var job = new ExternalJob(Source.AiTrainer, 5, "مهمة", "Studio", "contract", null, "$7/hr", "AI", List.of("a", "b"),
                "https://example.org/5", "Short", time, "https://example.org/apply", facts, time, time, null, "The whole text ".repeat(2000));
        copies.save(Source.AiTrainer, List.of(job), time);
        copies.save(Source.AiTrainer, List.of(job, job), time);
        copies.save(Source.Jobicy, List.of(), time);
        var kept = copies.read();
        assertEquals(List.of(job, job), kept.get(Source.AiTrainer).jobs());
        assertEquals(time, kept.get(Source.AiTrainer).fetchedAt());
        assertEquals(List.of(), kept.get(Source.Jobicy).jobs());
    }

    @Test
    void theDailyEmailLimitIsKeptInTheDatabase() {
        sentEmails.deleteAll();
        sentEmails.save(new SentEmail(SentEmail.Kind.RESET, Instant.now().minus(Duration.ofHours(25))));
        for (int i = 0; i < 15; i++) quota.use(SentEmail.Kind.RESET);
        assertThrows(ResponseStatusException.class, () -> quota.use(SentEmail.Kind.RESET));
        assertEquals(15, quota.sent(SentEmail.Kind.RESET));
        assertEquals(15, sentEmails.count(), "Older rows must not pile up");
        assertDoesNotThrow(() -> quota.use(SentEmail.Kind.SIGN_UP));
        sentEmails.deleteAll();
    }

    private Map<String, Object> registration(String email) {
        return Map.of("firstName", "Member", "lastName", "Test", "phone", "+20 100 123 4567", "email", email, "password", PASSWORD);
    }

    private Browser administrator(String email) throws Exception {
        var browser = new Browser();
        var user = users.findById(browser.join(email)).orElseThrow();
        user.setRole(Role.ADMIN);
        users.saveAndFlush(user);
        return browser;
    }

    private Map<String, Object> jobForm() {
        return new HashMap<>(Map.of("title", "Developer", "company", "Example",
                "description", "Build web applications", "jobType", "FULL_TIME",
                "requiredSkills", "Angular, Java", "salary", 15000.25, "location", "Alexandria"));
    }

    private int createJob(String title) {
        Job job = new Job();
        job.setTitle(title);
        job.setCompany("Example");
        job.setDescription("Test opening");
        job.setJobType(JobType.FULL_TIME);
        return jobs.saveAndFlush(job).getId();
    }

    private final class Browser {
        private final CookieManager cookies = new CookieManager();
        // Each browser is a separate visitor for the sign-up and login limits.
        private final String address;
        private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();

        Browser() {
            this(UUID.randomUUID().toString());
        }

        Browser(String address) {
            this.address = address;
        }

        void register(String email) throws Exception {
            post("/auth/register", registration(email), 201);
        }

        // The cookie, because the token in the answer looks different each time.
        String writeToken() throws Exception {
            get("/auth/csrf", 200);
            return cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals("JOBHUB_CSRF"))
                    .findFirst().orElseThrow().getValue();
        }

        int join(String email) throws Exception {
            register(email);
            return login(email);
        }

        int login(String email) throws Exception {
            var response = send("POST", "/auth/login", Map.of("email", email, "password", PASSWORD), true, 200);
            assertTrue(response.headers().allValues("set-cookie").stream()
                    .anyMatch(header -> header.toLowerCase(Locale.ROOT).contains("httponly")
                            && header.split(";", 2)[0].split("\\.").length == 3));
            // Anyone can read the middle of the token, so it holds no account number.
            String token = cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals("JOBHUB_SESSION"))
                    .findFirst().orElseThrow().getValue().split("\\.")[1];
            assertFalse(json.readTree(java.util.Base64.getUrlDecoder().decode(token)).has("sub"));
            var user = json.readTree(response.body()).get("user");
            assertFalse(user.has("password"));
            assertEquals("USER", user.get("role").asString());
            assertFalse(user.has("id"));
            return users.findAccounts(email.toLowerCase(Locale.ROOT)).get(0).getId();
        }

        JsonNode get(String path, Integer... expected) throws Exception {
            var response = send("GET", path, null, false, expected);
            return response.statusCode() == 200 ? json.readTree(response.body()) : null;
        }

        void post(String path, Object body, Integer... expected) throws Exception {
            write("POST", path, body, expected);
        }

        void write(String method, String path, Object body, Integer... expected) throws Exception {
            send(method, path, body, true, expected);
        }

        HttpResponse<byte[]> send(String method, String path, Object body, boolean csrf,
                                  Integer... expected) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api" + path))
                    .timeout(Duration.ofSeconds(15)).header("X-Vercel-Forwarded-For", address);
            if (csrf) request.header("X-XSRF-TOKEN", get("/auth/csrf", 200).get("token").asString());
            if (body instanceof byte[] bytes) {
                request.header("Content-Type", "application/pdf").method(method, HttpRequest.BodyPublishers.ofByteArray(bytes));
            } else if (body != null) {
                request.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)));
            } else {
                request.method(method, HttpRequest.BodyPublishers.noBody());
            }
            var response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            assertTrue(Set.of(expected).contains(response.statusCode()),
                    () -> method + " " + path + " expected " + Set.of(expected) + ", got " + response.statusCode());
            return response;
        }
    }
}

