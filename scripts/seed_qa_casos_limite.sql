-- Casos ficticios solicitados para CP-RF-GT-12-H y reporte sin titulo.
-- Carga manual, idempotente y atomica; no modifica expedientes existentes.
DO $qa$
DECLARE
  gid bigint; eid bigint; sid bigint; mid bigint; stid bigint; actor bigint;
BEGIN
  PERFORM pg_advisory_xact_lock(20261207, 1);
  INSERT INTO teachers(document_number, full_name, email)
    SELECT 'QA-DOC-SIN-HIST', 'Núñez Cutipa, Pedro', 'docente.qa.sin.historial@example.invalid'
    WHERE NOT EXISTS(SELECT 1 FROM teachers WHERE email='docente.qa.sin.historial@example.invalid');
  IF NOT EXISTS(SELECT 1 FROM expedients WHERE number='QA-EXP-2026-SIN-TITULO') THEN
    SELECT g.school_id, e.modality_id, e.created_by INTO sid, mid, actor
      FROM expedients e JOIN graduates g ON g.id=e.graduate_id
      WHERE e.number='QA-EXP-2026-004';
    SELECT id INTO stid FROM expedient_statuses WHERE name='Sustentado' AND is_active;
    IF sid IS NULL OR mid IS NULL OR stid IS NULL THEN
      RAISE EXCEPTION 'Faltan los catalogos o el expediente base QA-EXP-2026-004';
    END IF;
    SELECT id INTO gid FROM graduates WHERE document_number='QA-GR-SIN-TITULO' ORDER BY id LIMIT 1;
    IF gid IS NULL THEN
      INSERT INTO graduates(document_number, first_names, last_names, full_name, student_code, school_id, academic_program)
        VALUES('QA-GR-SIN-TITULO','Prueba Ficticia','Quispe Salas','Prueba Ficticia Quispe Salas',
          'QA-GR-SIN-TITULO',sid,'Pregrado') RETURNING id INTO gid;
    END IF;
    INSERT INTO expedients(number,start_date,graduate_id,modality_id,status_id,degree,observations,created_by,updated_by)
      VALUES('QA-EXP-2026-SIN-TITULO','2026-03-01',gid,mid,stid,'Título profesional',
        'DATOS FICTICIOS QA. Expediente sustentado sin trabajo/titulo registrado. Debe mostrarse como Sin título en el reporte.',actor,actor)
      RETURNING id INTO eid;
    INSERT INTO defenses(expedient_id,defense_date,result) VALUES(eid,'2026-11-30','Aprobado');
  END IF;
END $qa$;

SELECT t.id, t.full_name,
  (SELECT count(*) FROM expedient_advisors a WHERE a.teacher_id=t.id) AS asesorias,
  (SELECT count(*) FROM jury_members j WHERE j.teacher_id=t.id) AS jurados,
  (SELECT count(*) FROM jury_draw_members m WHERE m.teacher_id=t.id) AS sorteos
FROM teachers t WHERE email='docente.qa.sin.historial@example.invalid';
SELECT e.number, s.name AS estado, d.defense_date, d.result,
  CASE WHEN w.title IS NULL OR trim(w.title)='' THEN 'Sin título' ELSE w.title END AS titulo_reporte
FROM expedients e JOIN expedient_statuses s ON s.id=e.status_id
JOIN defenses d ON d.expedient_id=e.id LEFT JOIN research_works w ON w.expedient_id=e.id
WHERE e.number='QA-EXP-2026-SIN-TITULO';
