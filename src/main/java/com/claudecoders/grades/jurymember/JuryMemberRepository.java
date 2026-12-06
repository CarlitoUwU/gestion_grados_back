package com.claudecoders.grades.jurymember;

import com.claudecoders.grades.teacher.dto.TeacherParticipationCount;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JuryMemberRepository extends JpaRepository<JuryMember, Long> {
    String CURRENT_JURY_MEMBER =
            """
            not exists (select newer.id from JuryMember newer where newer.expedient = j.expedient
                and newer.juryRole = j.juryRole and newer.id > j.id)
            """;

    @Query(
            "select j from JuryMember j where j.teacher.id = :teacherId and "
                    + CURRENT_JURY_MEMBER
                    + " order by j.id desc")
    List<JuryMember> findCurrentByTeacherId(@Param("teacherId") Long teacherId);

    @Query(
            "select j.teacher.id as teacherId, count(j) as total from JuryMember j where "
                    + CURRENT_JURY_MEMBER
                    + " group by j.teacher.id")
    List<TeacherParticipationCount> countCurrentByTeacher();

    boolean existsByResolutionId(Long resolutionId);

    boolean existsByExpedientIdAndTeacherId(Long expedientId, Long teacherId);

    boolean existsByExpedientIdAndJuryRole(Long expedientId, JuryRole juryRole);

    List<JuryMember> findByExpedientIdOrderById(Long expedientId);

    List<JuryMember> findByTeacherIdOrderByIdDesc(Long teacherId);
}
