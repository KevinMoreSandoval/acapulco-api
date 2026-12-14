package com.adarksolutions.acapulco_indications.repository;

import java.util.UUID;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

import com.adarksolutions.acapulco_indications.entity.User;

public interface UserRepository extends JpaRepository<User, UUID> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);
    long countByActiveTrue();
    Optional<User> findByEmailIgnoreCase(String email);

    @Query(value = """
            select u from User u left join fetch u.profile p
            where (lower(u.email) like :search escape '!'
                or lower(concat(coalesce(p.firstName, ''), ' ', coalesce(p.lastName, ''))) like :search escape '!')
            and (:active is null or u.active = :active)
            and (:roleId is null or exists (select r from UserRole r where r.user = u and r.role.id = :roleId))
            """, countQuery = """
            select count(u) from User u left join u.profile p
            where (lower(u.email) like :search escape '!'
                or lower(concat(coalesce(p.firstName, ''), ' ', coalesce(p.lastName, ''))) like :search escape '!')
            and (:active is null or u.active = :active)
            and (:roleId is null or exists (select r from UserRole r where r.user = u and r.role.id = :roleId))
            """)
    Page<User> findForManagement(@Param("search") String search, @Param("active") Boolean active,
            @Param("roleId") UUID roleId, Pageable pageable);

}
