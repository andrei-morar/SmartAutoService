package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.User;
import com.smartautoservice.domain.entity.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    Optional<User> findByEmailIgnoreCase(String email);

    @Query("""
            select u from User u
            where u.role = :role
              and not exists (
                  select a.id from Appointment a
                  where a.mechanic = u
                    and a.scheduledAt >= :dayStart
                    and a.scheduledAt < :dayEnd
                    and a.status <> com.smartautoservice.domain.entity.AppointmentStatus.COMPLETED
              )
            order by u.fullName
            """)
    List<User> findAvailableMechanics(
            @Param("role") UserRole role,
            @Param("dayStart") java.time.LocalDateTime dayStart,
            @Param("dayEnd") java.time.LocalDateTime dayEnd);
}
