package com.jobs.jobhub.service;

import com.jobs.jobhub.enums.Role;
import com.jobs.jobhub.model.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public interface UserService {

    record Registration(@NotBlank @Size(max=100) String firstName,
                        @NotBlank @Size(max=100) String lastName,
                        @NotBlank @Email @Size(max=255) String email,
                        @NotBlank @Size(min=8, max=72) String password,
                        @Size(max=20) String phone, @Size(max=150) String specialization,
                        @Size(max=500) String skills, @Size(max=1000) String experience) {}

    record ProfileUpdate(@NotBlank @Size(max=100) String firstName,
                         @NotBlank @Size(max=100) String lastName,
                         @Size(max=20) String phone, @Size(max=150) String specialization,
                         @Size(max=500) String skills, @Size(max=1000) String experience) {}

    record Profile(int id, String firstName, String lastName, String email, String phone,
                   String specialization, String skills, String experience, Role role) {
        static Profile from(User user) {
            return new Profile(user.getId(), user.getFirstName(), user.getLastName(), user.getEmail(),
                    user.getPhone(), user.getSpecialization(), user.getSkills(), user.getExperience(),
                    user.getRole() == Role.ADMIN ? Role.ADMIN : Role.USER);
        }
    }

    Profile register(Registration form);
    Profile authenticate(String email, String password);
    Profile profile(int id);
    Profile update(int id, ProfileUpdate changes);
}
