package com.ediary.backend.user.teacher.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ediary.backend.common.error.ApplicationException;
import com.ediary.backend.schedule.entity.ScheduleEntry;
import com.ediary.backend.schedule.entity.SchoolClass;
import com.ediary.backend.schedule.entity.Subject;
import com.ediary.backend.schedule.repository.ScheduleRepository;
import com.ediary.backend.user.entity.AppUser;
import com.ediary.backend.user.entity.ParentProfile;
import com.ediary.backend.user.entity.StudentParentLink;
import com.ediary.backend.user.entity.StudentProfile;
import com.ediary.backend.user.profile.entity.UserAvatar;
import com.ediary.backend.user.profile.repository.UserAvatarRepository;
import com.ediary.backend.user.repository.StudentParentLinkRepository;
import com.ediary.backend.user.repository.StudentProfileRepository;
import com.ediary.backend.user.teacher.controller.TeacherStudentsController;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class TeacherStudentsServiceTest {
    @Mock private ScheduleRepository schedules;
    @Mock private StudentProfileRepository students;
    @Mock private StudentParentLinkRepository parents;
    @Mock private UserAvatarRepository avatars;

    private TeacherStudentsService service() {
        return new TeacherStudentsService(schedules, students, parents, avatars,
            Clock.fixed(Instant.parse("2026-09-27T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void onlyLoadsAssignedClassesAndDeduplicatesSubjects() {
        SchoolClass schoolClass = new SchoolClass();
        schoolClass.setId(1L);
        schoolClass.setNumber(9);
        schoolClass.setLetter("А");
        var math = assignment(schoolClass, 10L, "Математика", true);
        var inactive = assignment(schoolClass, 11L, "Фізика", false);
        when(schedules.findJournalAssignmentsForTeacher("teacher", "2026/2027"))
            .thenReturn(List.of(math, math, inactive));
        AppUser user = new AppUser();
        user.setId(22L);
        StudentProfile student = new StudentProfile();
        student.setId(7L);
        student.setUser(user);
        student.setSchoolClass(schoolClass);
        student.setSurname("Іваненко");
        student.setName("Артем");
        when(students.findAllBySchoolClassIdInOrderBySurnameAscNameAsc(List.of(1L)))
            .thenReturn(List.of(student));
        ParentProfile parent = new ParentProfile();
        parent.setId(8L);
        parent.setSurname("Іваненко");
        parent.setName("Олена");
        parent.setPhone("+380671112233");
        parent.setEmail("parent@example.com");
        when(parents.findAllByStudent_IdInOrderByPrimaryContactDesc(List.of(7L)))
            .thenReturn(List.of(new StudentParentLink(student, parent, true)));
        when(avatars.findUserIdsWithAvatars(List.of(22L))).thenReturn(Set.of(22L));

        var result = service().find("teacher");

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().fullName()).isEqualTo("Іваненко Артем");
        assertThat(result.getFirst().userId()).isEqualTo(22L);
        assertThat(result.getFirst().hasAvatar()).isTrue();
        assertThat(result.getFirst().subjects()).hasSize(1);
        assertThat(result.getFirst().subjects().getFirst().name()).isEqualTo("Математика");
        assertThat(result.getFirst().parents().getFirst().phone()).isEqualTo("+380671112233");
        verify(students).findAllBySchoolClassIdInOrderBySurnameAscNameAsc(List.of(1L));
    }

    @Test
    void noAssignmentsDoesNotLoadAnyStudentsOrContacts() {
        when(schedules.findJournalAssignmentsForTeacher("teacher", "2026/2027")).thenReturn(List.of());
        assertThat(service().find("teacher")).isEmpty();
        verifyNoInteractions(students, parents, avatars);
    }

    @Test
    void emptyClassDoesNotLoadParentContacts() {
        var schoolClass = new SchoolClass();
        schoolClass.setId(1L);
        when(schedules.findJournalAssignmentsForTeacher("teacher", "2026/2027"))
            .thenReturn(List.of(assignment(schoolClass, 10L, "Математика", true)));
        when(students.findAllBySchoolClassIdInOrderBySurnameAscNameAsc(anyList())).thenReturn(List.of());
        assertThat(service().find("teacher")).isEmpty();
        verifyNoInteractions(parents, avatars);
    }

    @Test
    void servesTheAuthorizedPhotoWithPrivateResponseHeaders() {
        var avatar = new UserAvatar();
        avatar.setContentType("image/jpeg");
        avatar.setImageData(new byte[] {1, 2, 3});
        when(avatars.findStudentAvatarForTeacher(7L, "teacher", "2026/2027")).thenReturn(Optional.of(avatar));
        var controller = new TeacherStudentsController(service());
        var authentication = new TestingAuthenticationToken("teacher", null, "ROLE_TEACHER");

        var response = controller.avatar(7L, authentication);

        assertThat(response.getBody()).containsExactly((byte) 1, (byte) 2, (byte) 3);
        assertThat(response.getHeaders().getContentType()).hasToString("image/jpeg");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    void unavailableAndUnauthorizedPhotosReturnTheSameError() {
        when(avatars.findStudentAvatarForTeacher(7L, "teacher", "2026/2027")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().findAvatar("teacher", 7L))
            .isInstanceOfSatisfying(ApplicationException.class, error ->
                assertThat(error.getCode()).isEqualTo("AVATAR_NOT_FOUND"));
    }

    private ScheduleEntry assignment(SchoolClass schoolClass, Long id, String title, boolean active) {
        var subject = new Subject();
        subject.setId(id);
        subject.setTitle(title);
        var entry = new ScheduleEntry();
        entry.setSchoolClass(schoolClass);
        entry.setSubject(subject);
        entry.setActive(active);
        return entry;
    }
}
