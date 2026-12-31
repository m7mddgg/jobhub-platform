package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.SocialLogin;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SocialLoginRepository extends JpaRepository<SocialLogin, String> {}
