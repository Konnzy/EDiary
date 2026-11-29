package com.ediary.backend.user.profile.repository;

import com.ediary.backend.user.profile.entity.UserAvatar;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserAvatarRepository extends JpaRepository<UserAvatar, Long> {
    @Query("select avatar.updatedAt from UserAvatar avatar where avatar.userId = :userId")
    java.util.Optional<java.time.LocalDateTime> findUpdatedAtByUserId(@Param("userId") Long userId);

    @Query("select avatar.userId from UserAvatar avatar where avatar.userId in :userIds")
    Set<Long> findUserIdsWithAvatars(@Param("userIds") Collection<Long> userIds);

    @Query("""
        select avatar from UserAvatar avatar where exists (
            select 1 from ScheduleEntry entry
            where entry.schoolClass.id = :classId and entry.active = true
              and entry.academicYear = :academicYear and entry.teacher.id = :teacherId
              and entry.teacher.user.id = avatar.userId
        )
        """)
    Optional<UserAvatar> findScheduledTeacherAvatar(
        @Param("teacherId") Long teacherId, @Param("classId") Long classId, @Param("academicYear") String academicYear
    );

    @Query("""
        select avatar from UserAvatar avatar
        join StudentProfile student on student.user = avatar.user
        where student.id = :studentId and exists (
            select 1 from ScheduleEntry entry
            where entry.schoolClass = student.schoolClass and entry.active = true
              and entry.academicYear = :academicYear and lower(entry.teacher.user.login) = lower(:login)
        )
        """)
    Optional<UserAvatar> findStudentAvatarForTeacher(
        @Param("studentId") Long studentId, @Param("login") String login, @Param("academicYear") String academicYear
    );
}
