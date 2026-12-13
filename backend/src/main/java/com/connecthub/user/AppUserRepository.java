package com.connecthub.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("""
            select candidate from AppUser candidate
            where candidate.id <> :excludeUserId
              and (lower(candidate.displayName) like lower(concat('%', :query, '%'))
                or lower(candidate.email) like lower(concat('%', :query, '%')))
            """)
    Page<AppUser> searchDirectory(
            @Param("excludeUserId") Long excludeUserId,
            @Param("query") String query,
            Pageable pageable
    );
}
