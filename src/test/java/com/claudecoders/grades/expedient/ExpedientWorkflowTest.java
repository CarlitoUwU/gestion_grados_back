package com.claudecoders.grades.expedient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.claudecoders.grades.expedient.dto.CompleteExpedientRequest;
import com.claudecoders.grades.expedient.dto.ExpedientProcessRequests;
import com.claudecoders.grades.expedient.dto.ExpedientRequest;
import com.claudecoders.grades.expedient.dto.ExpedientWriteRequest;
import com.claudecoders.grades.expedientstatus.ExpedientStatus;
import com.claudecoders.grades.expedientstatus.ExpedientStatusRepository;
import com.claudecoders.grades.graduate.GraduateRepository;
import com.claudecoders.grades.modality.DegreeModality;
import com.claudecoders.grades.modality.DegreeModalityRepository;
import com.claudecoders.grades.researchwork.ResearchWorkRepository;
import com.claudecoders.grades.school.School;
import com.claudecoders.grades.school.SchoolRepository;
import com.claudecoders.grades.shared.exception.BusinessValidationException;
import com.claudecoders.grades.shared.exception.ResourceNotFoundException;
import com.claudecoders.grades.teacher.Teacher;
import com.claudecoders.grades.teacher.TeacherRepository;
import com.claudecoders.grades.user.User;
import com.claudecoders.grades.user.UserRepository;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:workflow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.datasource.driver-class-name=org.h2.Driver",
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "spring.flyway.enabled=false",
            "spring.docker.compose.enabled=false",
            "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:9/jwks"
        })
public class ExpedientWorkflowTest {
    @Autowired ExpedientService service;
    @Autowired ExpedientProcessService processes;
    @Autowired ExpedientQueryService queries;
    @Autowired ExpedientRepository expedients;
    @Autowired GraduateRepository graduates;
    @Autowired ResearchWorkRepository research;
    @Autowired TeacherRepository teachers;
    @Autowired ExpedientStatusRepository statuses;
    @Autowired DegreeModalityRepository modalities;
    @Autowired SchoolRepository schools;
    @Autowired UserRepository users;
    @Autowired MockMvc mvc;
    @Autowired JsonMapper mapper;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute(
                "CREATE ALIAS IF NOT EXISTS unaccent FOR"
                        + " 'com.claudecoders.grades.expedient.ExpedientWorkflowTest.unaccent'");
        for (String table :
                List.of(
                        "jury_draw_members",
                        "jury_draws",
                        "jury_members",
                        "expedient_advisors",
                        "defenses",
                        "resolutions",
                        "research_works",
                        "expedients",
                        "graduates",
                        "schools",
                        "teachers",
                        "degree_modalities",
                        "expedient_statuses",
                        "users")) {
            jdbc.update("delete from " + table);
        }
    }

    public static String unaccent(String value) {
        return value == null
                ? null
                : Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    @Test
    void createsAggregateReusesGraduateAndUpdatesExistingResearch() {
        var created = service.create(request("EXP-2026-001", "Initial title", null), null);
        var second = service.create(request("EXP-2026-002", "Other title", null), null);
        assertThat(second.graduate().id()).isEqualTo(created.graduate().id());
        assertThat(graduates.count()).isEqualTo(1);
        var updated =
                service.update(
                        "EXP-2026-001", request("EXP-2026-001", "Updated title", null), null);
        assertThat(updated.research().id()).isEqualTo(created.research().id());
        assertThat(updated.research().title()).isEqualTo("Updated title");
        assertThat(research.count()).isEqualTo(2);
        assertThat(updated.graduate().fullName()).isEqualTo("Sofia Valdivia Paredes");
        assertThat(updated.graduate().studentCode()).isEqualTo("20193456");
    }

    @Test
    void reusingLegacyGraduatePreservesKnownNameParts() {
        var graduate = new com.claudecoders.grades.graduate.Graduate();
        graduate.setFirstNames("Sofia");
        graduate.setLastNames("Valdivia Paredes");
        graduate.setDocumentNumber("72345678");
        graduate = graduates.save(graduate);
        var created = service.create(request("EXP-2026-001", "Title", null), null);
        assertThat(created.graduate().id()).isEqualTo(graduate.getId());
        var persisted = graduates.findById(graduate.getId()).orElseThrow();
        assertThat(persisted.getFirstNames()).isEqualTo("Sofia");
        assertThat(persisted.getLastNames()).isEqualTo("Valdivia Paredes");
    }

    @Test
    void failedReferenceRollsBackExpedientAndGraduateEdits() {
        var created = service.create(request("EXP-2026-001", "Original title", null), null);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        "EXP-2026-001",
                                        request("EXP-CHANGED", "Changed title", Long.MAX_VALUE),
                                        null))
                .isInstanceOf(ResourceNotFoundException.class);
        var unchanged = queries.detail("EXP-2026-001");
        assertThat(unchanged.summary().number()).isEqualTo("EXP-2026-001");
        assertThat(unchanged.research().id()).isEqualTo(created.research().id());
        assertThat(unchanged.research().title()).isEqualTo("Original title");
        assertThatThrownBy(
                        () ->
                                service.create(
                                        request("EXP-FAILED", "Invalid", Long.MAX_VALUE), null))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(expedients.count()).isEqualTo(1);
        assertThat(graduates.count()).isEqualTo(1);
    }

    @Test
    void searchesFullNamesAndReturnsDistinctDatabasePages() {
        service.create(request("HIST-2026-001", "Title", null), null);
        service.create(request("HIST-2026-002", "Title", null), null);
        var first = queries.search("Sofia Valdivia", null, null, null, 2026, 0, 1);
        var second = queries.search("Sofia Valdivia", null, null, null, 2026, 1, 1);
        assertThat(first.totalElements()).isEqualTo(2);
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(queries.search("Sofía Valdivia", null, null, null, 2026, 0, 1).totalElements())
                .isEqualTo(2);
        assertThat(queries.search(null, null, null, null, null, 0, 1).totalElements()).isEqualTo(2);
        assertThat(first.content().getFirst().number())
                .isNotEqualTo(second.content().getFirst().number());
        assertThat(queries.detail("hist-2026-001").summary().number()).isEqualTo("HIST-2026-001");
        assertThat(queries.search(null, null, null, null, 2025, 0, 20).totalElements()).isZero();
    }

    @Test
    void academicUpsertsReuseResolutionsAndInvalidJuryPreservesAssignments() {
        service.create(request("EXP-2026-001", "Title", null), null);
        List<Long> ids = List.of(teacher("One"), teacher("Two"), teacher("Three"));
        var advisorRequest =
                new ExpedientProcessRequests.Advisor(
                        ids.get(0), "AS-001", LocalDate.of(2026, 4, 10));
        var advisor = processes.advisor("EXP-2026-001", advisorRequest, null).advisor();
        var repeated = processes.advisor("EXP-2026-001", advisorRequest, null).advisor();
        assertThat(repeated.id()).isEqualTo(advisor.id());
        assertThat(repeated.resolutionId()).isEqualTo(advisor.resolutionId());

        var members =
                List.of(
                        new ExpedientProcessRequests.JuryMemberInput(ids.get(0), "Presidente"),
                        new ExpedientProcessRequests.JuryMemberInput(ids.get(1), "Secretario"),
                        new ExpedientProcessRequests.JuryMemberInput(ids.get(2), "Vocal"));
        processes.jury("EXP-2026-001", new ExpedientProcessRequests.Jury("JR-001", members), null);
        var jury =
                processes
                        .jury(
                                "EXP-2026-001",
                                new ExpedientProcessRequests.Jury("JR-001", members),
                                null)
                        .jury();
        assertThat(jury).hasSize(3);
        var duplicated =
                List.of(
                        members.get(0),
                        new ExpedientProcessRequests.JuryMemberInput(ids.get(0), "Secretario"),
                        members.get(2));
        assertThatThrownBy(
                        () ->
                                processes.jury(
                                        "EXP-2026-001",
                                        new ExpedientProcessRequests.Jury("INVALID", duplicated),
                                        null))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(queries.detail("EXP-2026-001").jury()).isEqualTo(jury);
        assertThat(queries.detail("EXP-2026-001").resolutions())
                .noneMatch(r -> r.number().equals("INVALID"));

        var defenseRequest =
                new ExpedientProcessRequests.Defense(LocalDate.of(2026, 6, 15), "Aprobado");
        var defense = processes.defense("EXP-2026-001", defenseRequest, null).defense();
        assertThat(processes.defense("EXP-2026-001", defenseRequest, null).defense().id())
                .isEqualTo(defense.id());
        var status = new ExpedientStatus();
        status.setName("Observado");
        status = statuses.save(status);
        var result =
                processes.status(
                        "EXP-2026-001",
                        new ExpedientProcessRequests.Status("observado", "Falta constancia"),
                        null);
        assertThat(result.summary().statusId()).isEqualTo(status.getId());
        assertThat(result.observations()).isEqualTo("Falta constancia");
    }

    private Long teacher(String name) {
        Teacher teacher = new Teacher();
        teacher.setFullName(name);
        return teachers.save(teacher).getId();
    }

    @Test
    void completedExpedientRejectsModalityChangeButAllowsOtherEdits() {
        Long original = modality("Tesis");
        Long other = modality("Articulo");
        var created =
                service.create(withModality(request("EXP-CLOSED", "Title", null), original), null);
        var completed = new ExpedientStatus();
        completed.setName("Completado");
        completed = statuses.save(completed);
        var entity = expedients.findById(created.summary().id()).orElseThrow();
        entity.setStatus(completed);
        expedients.save(entity);

        assertThatThrownBy(
                        () ->
                                service.update(
                                        "EXP-CLOSED",
                                        withModality(request("EXP-CLOSED", "Changed", null), other),
                                        null))
                .isInstanceOf(BusinessValidationException.class)
                .satisfies(
                        error ->
                                assertThat(((BusinessValidationException) error).getErrors())
                                        .containsKey("modalityId"));
        assertThat(queries.detail("EXP-CLOSED").research().title()).isEqualTo("Title");
        assertThat(queries.detail("EXP-CLOSED").summary().modalityId()).isEqualTo(original);

        var updated =
                service.update(
                        "EXP-CLOSED",
                        withModality(request("EXP-CLOSED", "Edited title", null), original),
                        null);
        assertThat(updated.research().title()).isEqualTo("Edited title");
        assertThat(updated.summary().modalityId()).isEqualTo(original);
    }

    @Test
    void finalizedDefenseLocksModalityWhilePendingDefenseAllowsChange() {
        Long original = modality("Tesis");
        Long other = modality("Articulo");
        service.create(withModality(request("EXP-DEFENSE", "Title", null), original), null);
        processes.defense(
                "EXP-DEFENSE",
                new ExpedientProcessRequests.Defense(LocalDate.of(2026, 6, 1), "Pendiente"),
                null);
        service.update(
                "EXP-DEFENSE", withModality(request("EXP-DEFENSE", "Title", null), other), null);
        processes.defense(
                "EXP-DEFENSE",
                new ExpedientProcessRequests.Defense(LocalDate.of(2026, 6, 1), "Aprobado"),
                null);
        assertThatThrownBy(
                        () ->
                                service.update(
                                        "EXP-DEFENSE",
                                        withModality(
                                                request("EXP-DEFENSE", "Changed", null), original),
                                        null))
                .isInstanceOf(BusinessValidationException.class);
        assertThat(queries.detail("EXP-DEFENSE").summary().modalityId()).isEqualTo(other);
    }

    private Long modality(String name) {
        var modality = new DegreeModality();
        modality.setName(name);
        return modalities.save(modality).getId();
    }

    @Test
    void legacyCreationAcceptsGraduateIdAndBothUpdateEndpointsEnforceModalityLock()
            throws Exception {
        var user = new User();
        user.setGoogleSubject("workflow-admin");
        user.setFullName("Administrador QA");
        user.setEmail("workflow-admin@unsa.edu.pe");
        users.save(user);
        var school = new School();
        school.setName("Escuela QA");
        school = schools.save(school);
        Long original = modality("Tesis");
        Long other = modality("Articulo");
        var created =
                service.create(
                        withModality(request("EXP-BASE", "Title", school.getId()), original), null);
        var registered = new ExpedientStatus();
        registered.setName("Registrado");
        registered = statuses.save(registered);
        var legacy =
                new ExpedientRequest(
                        "EXP-LEGACY",
                        LocalDate.of(2026, 3, 15),
                        created.summary().graduateId(),
                        original,
                        registered.getId(),
                        null,
                        null);
        mvc.perform(
                        post("/api/v1/expedients/legacy")
                                .with(jwt().jwt(token -> token.subject("workflow-admin")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(mapper.writeValueAsString(legacy)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.graduateId").value(created.summary().graduateId()));

        var completed = new ExpedientStatus();
        completed.setName("Completado");
        completed = statuses.save(completed);
        var entity = expedients.findById(created.summary().id()).orElseThrow();
        entity.setStatus(completed);
        expedients.save(entity);
        var complete =
                new CompleteExpedientRequest(
                        "EXP-BASE",
                        legacy.startDate(),
                        other,
                        registered.getId(),
                        new CompleteExpedientRequest.GraduateInput(
                                "72345678",
                                "Sofia",
                                "Valdivia Paredes",
                                null,
                                school.getId(),
                                "Pregrado"),
                        new CompleteExpedientRequest.ResearchInput("Changed title", null));
        mvc.perform(
                        put("/api/v1/expedients/" + entity.getId() + "/complete")
                                .with(jwt().jwt(token -> token.subject("workflow-admin")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(mapper.writeValueAsString(complete)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.modalityId").exists());
        mvc.perform(
                        put("/api/v1/expedients/EXP-BASE")
                                .with(jwt().jwt(token -> token.subject("workflow-admin")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        mapper.writeValueAsString(
                                                withModality(
                                                        request(
                                                                "EXP-BASE",
                                                                "Changed title",
                                                                school.getId()),
                                                        other))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.modalityId").exists());
        assertThat(queries.detail("EXP-BASE").summary().modalityId()).isEqualTo(original);
        assertThat(queries.detail("EXP-BASE").summary().statusName()).isEqualTo("Completado");
        assertThat(queries.detail("EXP-BASE").research().title()).isEqualTo("Title");
    }

    private ExpedientWriteRequest withModality(ExpedientWriteRequest request, Long modalityId) {
        return new ExpedientWriteRequest(
                request.number(),
                request.startDate(),
                request.degree(),
                modalityId,
                request.statusId(),
                request.observations(),
                request.graduate(),
                request.research());
    }

    @Test
    void drawRequiresAnExistingExpedientAndDistinctTeachers() {
        Long teacherId = teacher("Docente de prueba");
        var request =
                new ExpedientProcessRequests.Draw(
                        LocalDate.of(2026, 5, 1), "SORTEO-QA", List.of(teacherId));
        assertThatThrownBy(() -> processes.draw("SIN-EXPEDIENTE", request, null))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(jdbc.queryForObject("select count(*) from jury_draws", Long.class)).isZero();

        service.create(request("EXP-2026-001", "Title", null), null);
        var repeated =
                new ExpedientProcessRequests.Draw(
                        request.drawDate(),
                        request.resolutionNumber(),
                        List.of(teacherId, teacherId));
        assertThatThrownBy(() -> processes.draw("EXP-2026-001", repeated, null))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(queries.detail("EXP-2026-001").draws()).isEmpty();
    }

    @Autowired com.claudecoders.grades.report.ReportService reports;

    @Test
    void namesRejectInvalidCharactersAndOver300WithoutSaving() {
        var base = request("QA-NAMES", "Title", null);
        for (String name : List.of("12345 ##", "Ana123", "Ana #", "A".repeat(301))) {
            var invalid = withName(base, name);
            assertThatThrownBy(() -> service.create(invalid, null))
                    .isInstanceOf(BusinessValidationException.class);
        }
        assertThat(graduates.count()).isZero();
        assertThat(expedients.count()).isZero();
        String boundary = "Á".repeat(298) + " Ñ";
        var created = service.create(withName(base, boundary), null);
        assertThat(created.graduate().fullName()).hasSize(300).isEqualTo(boundary);
        assertThatThrownBy(() -> service.update("QA-NAMES", withName(base, "12345 ##"), null))
                .isInstanceOf(BusinessValidationException.class);
        assertThat(queries.detail("QA-NAMES").graduate().fullName()).isEqualTo(boundary);
        service.update("QA-NAMES", withName(base, "María-José O’Connor"), null);
        assertThat(queries.detail("QA-NAMES").graduate().fullName())
                .isEqualTo("María-José O’Connor");
    }

    @Test
    void apiValidatesNamesAndSemesterAndReturnsEmptyTeacherHistory() throws Exception {
        var user = new User();
        user.setGoogleSubject("qa-observations");
        user.setFullName("Administrador QA");
        user.setEmail("qa-observations@unsa.edu.pe");
        users.save(user);
        var auth = jwt().jwt(token -> token.subject("qa-observations"));
        long tid = teacher("Pedro Núñez Cutipa");
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/api/v1/teachers/" + tid + "/history")
                                .with(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/api/v1/reports/draws")
                                .param("semester", "3")
                                .with(auth))
                .andExpect(status().isBadRequest());
        var base = request("QA-NAMES-API", "Title", null);
        for (String name : List.of("12345 ##", "A".repeat(301))) {
            mvc.perform(
                            post("/api/v1/expedients")
                                    .with(auth)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(mapper.writeValueAsString(withName(base, name))))
                    .andExpect(status().isBadRequest());
        }
        assertThat(expedients.count()).isZero();
        mvc.perform(
                        post("/api/v1/expedients")
                                .with(auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        mapper.writeValueAsString(withName(base, "A".repeat(300)))))
                .andExpect(status().isCreated());
        mvc.perform(
                        put("/api/v1/expedients/QA-NAMES-API")
                                .with(auth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(mapper.writeValueAsString(withName(base, "12345 ##"))))
                .andExpect(status().isBadRequest());
        assertThat(queries.detail("QA-NAMES-API").graduate().fullName()).hasSize(300);
    }

    @Test
    void sharedGraduateFullNameChangeConflictsAndPreservesBothExpedients() throws Exception {
        var user = new User();
        user.setGoogleSubject("shared-graduate-admin");
        user.setFullName("Administrador QA");
        user.setEmail("shared-graduate-admin@unsa.edu.pe");
        users.save(user);
        var auth = jwt().jwt(token -> token.subject(user.getGoogleSubject()));
        var school = new School();
        school.setName("Escuela QA");
        school = schools.save(school);
        long modalityId = modality("Tesis");
        var state = new ExpedientStatus();
        state.setName("Registrado");
        state = statuses.save(state);
        var first =
                service.create(
                        withModality(
                                request("SHARED-FIRST", "Original title", school.getId()),
                                modalityId),
                        null);
        var second =
                service.create(
                        withModality(
                                request("SHARED-SECOND", "Other title", school.getId()),
                                modalityId),
                        null);
        assertThat(first.summary().graduateId()).isEqualTo(second.summary().graduateId());
        var graduate = graduates.findById(first.summary().graduateId()).orElseThrow();
        graduate.setFirstNames("");
        graduate.setLastNames("");
        graduate.setFullName("Nombre Completo");
        graduates.saveAndFlush(graduate);
        for (String name : List.of("Nombre Completo", "Nombre Nuevo")) {
            var complete =
                    new CompleteExpedientRequest(
                            "SHARED-FIRST",
                            first.summary().startDate(),
                            modalityId,
                            state.getId(),
                            new CompleteExpedientRequest.GraduateInput(
                                    "72345678", null, null, name, school.getId(), "Pregrado"),
                            new CompleteExpedientRequest.ResearchInput("Original title", null));
            mvc.perform(
                            put("/api/v1/expedients/" + first.summary().id() + "/complete")
                                    .with(auth)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(mapper.writeValueAsString(complete)))
                    .andExpect(
                            name.equals("Nombre Completo")
                                    ? status().isOk()
                                    : status().isConflict());
        }
        assertThat(queries.detail("SHARED-FIRST").summary().graduateName())
                .isEqualTo("Nombre Completo");
        assertThat(queries.detail("SHARED-SECOND").summary().graduateName())
                .isEqualTo("Nombre Completo");
        assertThat(queries.detail("SHARED-FIRST").research().title()).isEqualTo("Original title");
    }

    private ExpedientWriteRequest withName(ExpedientWriteRequest r, String name) {
        return new ExpedientWriteRequest(
                r.number(),
                r.startDate(),
                r.degree(),
                r.modalityId(),
                r.statusId(),
                r.observations(),
                new ExpedientWriteRequest.GraduateInput(
                        name,
                        r.graduate().documentNumber(),
                        r.graduate().studentCode(),
                        r.graduate().schoolId(),
                        r.graduate().academicProgram()),
                r.research());
    }

    @Test
    void reportsFilterDrawSemesterAndShowDefendedWorkWithoutTitle() {
        var created = service.create(request("QA-REPORT", "Title", null), null);
        Long tid = teacher("Pedro Núñez Cutipa");
        processes.draw(
                "QA-REPORT",
                new ExpedientProcessRequests.Draw(
                        LocalDate.of(2026, 6, 30), "QA-JUN", List.of(tid)),
                null);
        processes.draw(
                "QA-REPORT",
                new ExpedientProcessRequests.Draw(LocalDate.of(2026, 7, 1), "QA-JUL", List.of(tid)),
                null);
        assertThat(reports.draws(2026, null, 1).rows()).hasSize(1);
        assertThat(reports.draws(2026, null, 1).rows().getFirst().getFirst())
                .isEqualTo(LocalDate.of(2026, 6, 30));
        assertThat(reports.draws(2026, null, 2).rows()).hasSize(1);
        assertThat(reports.draws(2026, null, 2).rows().getFirst().getFirst())
                .isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(reports.draws(2026, null).rows()).hasSize(2);
        assertThat(reports.draws(2025, null, 1).rows()).isEmpty();
        assertThat(reports.draws(2026, Long.MAX_VALUE, 1).rows()).isEmpty();
        processes.defense(
                "QA-REPORT",
                new ExpedientProcessRequests.Defense(LocalDate.of(2026, 7, 2), "Aprobado"),
                null);
        research.deleteById(created.research().id());
        assertThat(reports.defendedWorks(2026, null, null).rows()).hasSize(1);
        assertThat(reports.defendedWorks(2026, null, null).rows().getFirst().get(4))
                .isEqualTo("Sin título");
    }

    private ExpedientWriteRequest request(String number, String title, Long schoolId) {
        return new ExpedientWriteRequest(
                number,
                LocalDate.of(2026, 3, 15),
                "Título profesional",
                null,
                null,
                "Ingreso inicial",
                new ExpedientWriteRequest.GraduateInput(
                        "Sofia Valdivia Paredes", "72345678", "20193456", schoolId, "Pregrado"),
                new ExpedientWriteRequest.ResearchInput(title));
    }
}
