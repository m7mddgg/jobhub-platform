package com.jobs.jobhub.service;

import com.jobs.jobhub.enums.Role;
import com.jobs.jobhub.model.User;
import com.jobs.jobhub.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

@Service
public class UserServiceImpl implements UserService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final String dummyHash;

    public UserServiceImpl(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Override
    public NewAccount prepare(Registration form) {
        String email = normalize(form.email());
        if (tooLong(form.password())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password exceeds 72 bytes");
        }
        if (!users.findAccounts(email).isEmpty()) throw duplicateEmail();
        return new NewAccount(email, passwords.encode(form.password()),
                new ProfileUpdate(form.firstName(), form.lastName(), form.phone(),
                        form.specialization(), form.skills(), form.experience()));
    }

    @Override
    public Profile create(NewAccount account, boolean emailConfirmed) {
        if (!users.findAccounts(account.email()).isEmpty()) throw duplicateEmail();
        User user = new User();
        user.setEmail(account.email());
        user.setPassword(account.passwordHash());
        user.setEmailConfirmed(emailConfirmed);
        user.setRole(Role.USER);
        applyChanges(user, account.details());
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException conflict) {
            if (!users.findAccounts(account.email()).isEmpty()) throw duplicateEmail();
            throw conflict;
        }
        return Profile.from(user);
    }

    private static ResponseStatusException duplicateEmail() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
    }

    @Override
    public Checked authenticate(String email, String password) {
        var matches = users.findAccounts(normalize(email));
        var user = matches.size() == 1 ? matches.get(0) : null;
        String hash = user != null ? user.getPassword() : dummyHash;
        if (tooLong(password) || !passwords.matches(password, hash) || user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        return new Checked(Profile.from(user), hash);
    }

    static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > 72;
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private User account(int id) {
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @Override
    public Profile profile(int id) {
        return Profile.from(account(id));
    }

    @Override
    @Transactional
    public Profile update(int id, ProfileUpdate changes) {
        User user = account(id);
        applyChanges(user, changes);
        return Profile.from(user);
    }

    private void applyChanges(User user, ProfileUpdate form) {
        user.setFirstName(form.firstName().strip());
        user.setLastName(form.lastName().strip());
        user.setPhone(form.phone());
        user.setSpecialization(form.specialization());
        user.setSkills(form.skills());
        user.setExperience(form.experience());
    }
}
