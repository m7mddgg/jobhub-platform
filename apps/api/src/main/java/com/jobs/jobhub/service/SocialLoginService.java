package com.jobs.jobhub.service;

import com.jobs.jobhub.enums.Role;
import com.jobs.jobhub.model.SocialLogin;
import com.jobs.jobhub.model.User;
import com.jobs.jobhub.repository.LoginSessionRepository;
import com.jobs.jobhub.repository.PendingAccountRepository;
import com.jobs.jobhub.repository.SocialLoginRepository;
import com.jobs.jobhub.repository.UserRepository;
import com.jobs.jobhub.service.SocialClient.Person;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class SocialLoginService {
    public record Member(int userId, boolean created) {
        // Nobody has this account yet, and the visitor only asked to sign in.
        public static final Member UNKNOWN = new Member(0, false);
    }

    private final SocialLoginRepository logins;
    private final UserRepository users;
    private final PendingAccountRepository pending;
    private final LoginSessionRepository sessions;
    private final PasswordEncoder passwords;

    public SocialLoginService(SocialLoginRepository logins, UserRepository users, PendingAccountRepository pending,
                              LoginSessionRepository sessions, PasswordEncoder passwords) {
        this.logins = logins;
        this.users = users;
        this.pending = pending;
        this.sessions = sessions;
        this.passwords = passwords;
    }

    // Empty when the provider did not confirm an email address that we can use.
    @Transactional
    public Optional<Member> signIn(SocialProvider provider, Person person, boolean signUp) {
        String id = provider.name() + ":" + person.id();
        var known = logins.findById(id);
        if (known.isPresent()) return Optional.of(new Member(known.get().getUserId(), false));

        // An unconfirmed address could belong to someone else, so it must never open their account.
        if (!person.emailConfirmed() || person.email().length() > 255 || !person.email().matches(UserService.EMAIL)) {
            return Optional.empty();
        }
        String email = UserServiceImpl.normalize(person.email());
        var matches = users.findAccounts(email);
        if (matches.size() > 1) return Optional.empty();
        boolean created = matches.isEmpty();
        if (created && !signUp) return Optional.of(Member.UNKNOWN);
        User user = created ? create(person, email) : claim(matches.get(0));
        logins.save(new SocialLogin(id, user.getId()));
        return Optional.of(new Member(user.getId(), created));
    }

    // A stranger may have made this account with the owner's address and be waiting for the owner to use it.
    private User claim(User user) {
        if (!user.isEmailConfirmed()) {
            setUnknownPassword(user);
            users.saveAndFlush(user);
            sessions.deleteForUser(user.getId());
        }
        return user;
    }

    // Nobody knows the new password. The owner can choose one later with "Forgot password?".
    private void setUnknownPassword(User user) {
        user.setPassword(passwords.encode(EmailToken.create()));
        user.setEmailConfirmed(true);
    }

    private User create(Person person, String email) {
        User user = new User();
        user.setEmail(email);
        setUnknownPassword(user);
        String firstName = name(person.firstName());
        user.setFirstName(firstName.isEmpty() ? name(email.substring(0, email.indexOf('@'))) : firstName);
        user.setLastName(name(person.lastName()));
        user.setRole(Role.USER);
        users.saveAndFlush(user);
        pending.deleteForEmail(email);
        return user;
    }

    private static String name(String text) {
        String clean = text.replaceAll("\\p{Cntrl}", " ").strip();
        return clean.length() > 100 ? clean.substring(0, 100).strip() : clean;
    }
}
