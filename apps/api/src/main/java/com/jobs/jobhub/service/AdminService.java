package com.jobs.jobhub.service;

import com.jobs.jobhub.assistant.AssistantQuota;
import com.jobs.jobhub.assistant.AssistantService;
import com.jobs.jobhub.enums.Role;
import com.jobs.jobhub.model.AdminAction;
import com.jobs.jobhub.model.SentEmail.Kind;
import com.jobs.jobhub.model.SocialLogin;
import com.jobs.jobhub.model.User;
import com.jobs.jobhub.repository.*;
import com.jobs.jobhub.service.RemoteJobService.SourceStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class AdminService {
    private static final Logger log = LoggerFactory.getLogger(AdminService.class);
    private static final int PAGE_SIZE = 20;

    public record Emails(int sent, int limit) {}
    public record Assistant(boolean on, int messages, int limit) {}
    public record Overview(long members, long newMembers, long waiting, Emails signUpEmails, Emails resetEmails,
                           Assistant assistant, List<SourceStatus> sources) {}
    // Only what is needed to recognise an account. Phone numbers, CVs and saved projects stay private.
    public record Member(String id, String name, String email, Instant joined, boolean social, boolean admin) {}
    public record Members(List<Member> members, long total) {}

    private final UserRepository users;
    private final PendingAccountRepository pending;
    private final SocialLoginRepository socialLogins;
    private final LoginSessionRepository sessions;
    private final PasswordResetRepository resets;
    private final SavedJobRepository savedJobs;
    private final SavedSearchRepository searches;
    private final ResumeRepository resumes;
    private final ApplicationRepository applications;
    private final AdminActionRepository actions;
    private final EmailQuota emails;
    private final RemoteJobService jobs;
    private final AssistantService assistant;
    private final AssistantQuota assistantQuota;
    private final PublicIds ids;

    public AdminService(UserRepository users, PendingAccountRepository pending, SocialLoginRepository socialLogins,
                        LoginSessionRepository sessions, PasswordResetRepository resets, SavedJobRepository savedJobs, SavedSearchRepository searches,
                        ResumeRepository resumes, ApplicationRepository applications, AdminActionRepository actions, EmailQuota emails,
                        RemoteJobService jobs, AssistantService assistant, AssistantQuota assistantQuota,
                        PublicIds ids) {
        this.users = users;
        this.pending = pending;
        this.socialLogins = socialLogins;
        this.sessions = sessions;
        this.resets = resets;
        this.savedJobs = savedJobs;
        this.searches = searches;
        this.resumes = resumes;
        this.applications = applications;
        this.actions = actions;
        this.emails = emails;
        this.jobs = jobs;
        this.assistant = assistant;
        this.assistantQuota = assistantQuota;
        this.ids = ids;
    }

    public Overview overview() {
        Instant now = Instant.now();
        return new Overview(users.count(), users.countByCreatedAtAfter(now.minus(Duration.ofDays(7))),
                pending.countByExpiresAtAfter(now), emails(Kind.SIGN_UP), emails(Kind.RESET),
                new Assistant(assistant.enabled(), assistantQuota.used(), assistantQuota.limit()), jobs.status());
    }

    private Emails emails(Kind kind) {
        return new Emails(emails.sent(kind), EmailQuota.limit(kind));
    }

    public Members members(String text, int page) {
        String like = "%" + text.strip().toLowerCase(Locale.ROOT).replaceAll("[!%_\\[]", "!$0") + "%";
        var found = users.search(like, PageRequest.of(page, PAGE_SIZE));
        var social = socialLogins.findByUserIdIn(found.map(User::getId).toList()).stream()
                .map(SocialLogin::getUserId).collect(Collectors.toSet());
        return new Members(found.map(user -> new Member(ids.of(PublicIds.Kind.MEMBER, user.getId()),
                (user.getFirstName() + " " + user.getLastName()).strip(), user.getEmail(), user.getCreatedAt(),
                social.contains(user.getId()), user.getRole() == Role.ADMIN)).toList(), found.getTotalElements());
    }

    // Removes everything that belongs to the account.
    @Transactional
    public void delete(int id, int adminId) {
        User user = users.lock(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (user.getRole() == Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An administrator cannot be deleted here");
        }
        applications.deleteForUser(id);
        savedJobs.deleteForUser(id);
        searches.deleteForUser(id);
        resumes.deleteForUser(id);
        socialLogins.deleteForUser(id);
        resets.deleteForUser(id);
        sessions.deleteForUser(id);
        pending.deleteForEmail(UserServiceImpl.normalize(user.getEmail()));
        users.delete(user);
        actions.save(new AdminAction(adminId, AdminAction.Kind.DELETE_ACCOUNT, Integer.toString(id)));
        log.info("Administrator {} deleted account {}", adminId, id);
    }
}
