package com.claudecoders.grades.teacher.dto;

import com.claudecoders.grades.teacher.Teacher;

public record TeacherDirectoryItem(
        Long id,
        String documentNumber,
        String fullName,
        String email,
        long advisorCount,
        long juryCount) {
    public static TeacherDirectoryItem from(Teacher teacher, long advisorCount, long juryCount) {
        return new TeacherDirectoryItem(
                teacher.getId(),
                teacher.getDocumentNumber(),
                teacher.getFullName(),
                teacher.getEmail(),
                advisorCount,
                juryCount);
    }
}
