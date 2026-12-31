package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.SocialLogin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SocialLoginRepository extends JpaRepository<SocialLogin, String> {
    List<SocialLogin> findByUserIdIn(List<Integer> userIds);

    @Modifying
    @Query("delete from SocialLogin x where x.userId = :userId")
    void deleteForUser(int userId);
}
