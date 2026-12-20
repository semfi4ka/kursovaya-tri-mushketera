package com.example.kursach.api.repository;

import com.example.kursach.api.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface UserRepository
        extends JpaRepository<User, Long> {

    boolean existsByUsernameIgnoreCaseOrEmailIgnoreCase(String username, String email);

    Optional<User> findFirstByUsernameIgnoreCaseOrEmailIgnoreCase(String username, String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :userId")
    Optional<User> findByIdForPublication(@Param("userId") long userId);

    @Modifying
    @Transactional
    @Query("""
            UPDATE User u SET u.surname = :surname, u.firstName = :firstName, u.patronymic = :patronymic,
                               u.about = :about, u.clientNotes = :clientNotes WHERE u.id = :userId
            """)
    int updateProfile(@Param("userId") long userId, @Param("surname") String surname,
                      @Param("firstName") String firstName, @Param("patronymic") String patronymic,
                      @Param("about") String about, @Param("clientNotes") String clientNotes);

    @Query(value = """
            SELECT profile_photo AS photoBytes, profile_photo_content_type AS contentType
            FROM users WHERE id = :userId
            """, nativeQuery = true)
    Optional<ProfilePhoto> findProfilePhoto(@Param("userId") long userId);

    @Modifying
    @Transactional
    @Query(value = """
            UPDATE users SET profile_photo = :bytes, profile_photo_content_type = :contentType
            WHERE id = :userId
            """, nativeQuery = true)
    void updateProfilePhoto(@Param("userId") long userId, @Param("bytes") byte[] bytes,
                            @Param("contentType") String contentType);

    interface ProfilePhoto {
        byte[] getPhotoBytes();

        String getContentType();
    }
}
