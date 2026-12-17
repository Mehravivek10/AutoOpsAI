package com.autoops.repository;

import com.autoops.entity.RefreshToken;
import com.autoops.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByToken(String token);
    @Query("select t.user.username from RefreshToken t where t.token = :token")
    Optional<String> findUsernameByToken(String token);

    @Modifying
    @Query("delete from RefreshToken t where t.user = :user")
    void deleteByUser(User user);
}

