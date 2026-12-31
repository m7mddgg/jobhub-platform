package com.jobs.jobhub.service;

import com.jobs.jobhub.enums.Role;
import com.jobs.jobhub.model.SocialLogin;
import com.jobs.jobhub.model.User;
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
    public record Member(int userId, boolean created) {}

    private final SocialLoginRepository logins;
    private final UserRepository users;
    private final PendingAccountRepository pending;
    private final PasswordEncoder passwords;

    public SocialLoginService(SocialLoginRepository logins, UserRepository users, PendingAccountRepository pending,
                              PasswordEncoder passwords) {
        this.logins = logins;
        this.users = users;
        this.pending = pending;
        this.passwords = passwords;
    }

    // Empty when the provider did not confirm an email address that we can use.
    @Transactional
    public Optional<Member> signIn(SocialProvider provider, Person person) {
        String id = provider.name() + ":" + person.id();
        var known = logins.findById(id);
        if (known.isPresent()) return Optional.of(new Member(known.get().getUserId(), false));

        // An unconfirmed address could belong to someone else, so it must never open their account.
        String email = UserServiceImpl.normalize(person.email());
        if (!person.emailConfirmed() || email.isEmpty() || email.length() > 255 || !email.contains("@")) {
            return Optional.empty();
        }
        var matches = users.findAccounts(email);
        if (matches.size() > 1) return Optional.empty();
        boolean created = matches.isEmpty();
        User user = created ? create(person, email) : matches.get(0);
        logins.save(new SocialLogin(id, user.getId()));
        return Optional.of(new Member(user.getId(), created));
    }

    private User create(Person person, String email) {
        User user = new User();
        user.setEmail(email);
        // Nobody knows this password. The owner can choose one later with "Forgot password?".
        user.setPassword(passwords.encode(EmailToken.create()));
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
