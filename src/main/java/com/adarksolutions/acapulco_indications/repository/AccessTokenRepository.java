package com.adarksolutions.acapulco_indications.repository;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import com.adarksolutions.acapulco_indications.entity.AccessToken;

public interface AccessTokenRepository extends JpaRepository<AccessToken, String> {
    @Modifying
    @Query("delete from AccessToken t where t.expiresAt <= :now")
    int deleteExpired(Instant now);

    @Modifying
    @Query("delete from AccessToken t where t.tokenHash = :hash")
    int revoke(String hash);
}
