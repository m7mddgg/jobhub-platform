package com.jobs.jobhub.service;

import com.jobs.jobhub.enums.Role;
import com.jobs.jobhub.model.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public interface UserService {
    // PostgreSQL cannot store the NUL character.
    String NO_NUL = "[^\\x00]*";
    // One plain address. Some letters from other alphabets turn into English ones in lower case, so they could
    // open someone else's account.
    String EMAIL = "[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-zA-Z0-9.-]+";

    // 7 to 19 digits with spaces, brackets or dashes between them.
    String PHONE = "\\+?[0-9][0-9 ()-]{6,18}";

    record Registration(@NotBlank @Size(max=100) @Pattern(regexp=NO_NUL) String firstName,
                        @NotBlank @Size(max=100) @Pattern(regexp=NO_NUL) String lastName,
                        @NotBlank @Email @Size(max=255) @Pattern(regexp=EMAIL) String email,
                        @NotBlank @Size(min=8, max=72) String password,
                        @NotBlank @Size(max=20) @Pattern(regexp=PHONE) String phone,
                        @Size(max=150) @Pattern(regexp=NO_NUL) String specialization,
                        @Size(max=500) @Pattern(regexp=NO_NUL) String skills,
                        @Size(max=1000) @Pattern(regexp=NO_NUL) String experience) {}

    record ProfileUpdate(@NotBlank @Size(max=100) @Pattern(regexp=NO_NUL) String firstName,
                         @NotBlank @Size(max=100) @Pattern(regexp=NO_NUL) String lastName,
                         @NotBlank @Size(max=20) @Pattern(regexp=PHONE) String phone,
                         @Size(max=150) @Pattern(regexp=NO_NUL) String specialization,
                         @Size(max=500) @Pattern(regexp=NO_NUL) String skills,
                         @Size(max=1000) @Pattern(regexp=NO_NUL) String experience) {}

    record Profile(@JsonIgnore int id, String firstName, String lastName, String email, String phone,
                   String specialization, String skills, String experience, Role role) {
        static Profile from(User user) {
            return new Profile(user.getId(), user.getFirstName(), user.getLastName(), user.getEmail(),
                    user.getPhone(), user.getSpecialization(), user.getSkills(), user.getExperience(),
                    user.getRole() == Role.ADMIN ? Role.ADMIN : Role.USER);
        }
    }

    // A checked sign-up. The password is already hashed.
    record NewAccount(String email, String passwordHash, ProfileUpdate details) {}

    // The hash shows later whether the password changed while it was being checked.
    record Checked(Profile user, String passwordHash) {}

    NewAccount prepare(Registration form);
    Profile create(NewAccount account, boolean emailConfirmed);
    Checked authenticate(String email, String password);
    Profile profile(int id);
    Profile update(int id, ProfileUpdate changes);
}
