-- Datos ficticios para QA. Ejecutar manualmente en Neon SQL Editor.
-- No es una migracion Flyway ni se ejecuta al iniciar la aplicacion.
-- Identificadores QA-* y correos example.invalid. No crea accesos.
-- Una sola transaccion: cualquier error revierte toda la carga.
DO $qa$
DECLARE
    schools_ text[] := ARRAY['Administración','Economía','Educación','Ingeniería Civil','Ingeniería de Sistemas'];
    statuses_ text[] := ARRAY['Registrado','Observado','En trámite','Sustentado','Completado'];
    modalities_ text[] := ARRAY['Tesis','Artículo de investigación'];
    names_ text[] := ARRAY['Ana Lucía','Bruno Mateo','Carla Sofía','Diego Andrés','Elena Isabel'];
    surnames_ text[] := ARRAY['Quispe Salas','Mamani Torres','Flores Rojas','Vargas Medina','Paredes Castro'];
    teacher_names text[] := ARRAY['Lucía Salazar','Martín Rojas','Elena Vargas','Raúl Medina','Patricia Flores','Diego Torres','Carmen Paredes','Andrés Castro'];
    roles_ text[] := ARRAY['PRESIDENTE','SECRETARIO','VOCAL'];
    titles_ text[] := ARRAY['Gestión documental municipal','Indicadores de desarrollo regional','Recursos digitales para el aprendizaje','Evaluación de infraestructura urbana','Sistema de seguimiento de trámites académicos'];
    yr integer; pos integer; idx integer; member integer;
    sid bigint; mid bigint; stid bigint; gid bigint; eid bigint;
    advisor_id bigint; jury_resolution bigint; draw_id bigint; tid bigint; actor bigint;
    num text; doc text; mail text; start_ date; assignment_ date; defense_ date;
BEGIN
    -- Serializa ejecuciones repetidas de esta misma carga.
    PERFORM pg_advisory_xact_lock(20261204, 1);
    SELECT id INTO actor FROM users
      WHERE is_active AND role='ADMIN_GT'
        AND full_name ILIKE '%Jorge%Condorios%'
      ORDER BY id LIMIT 1;
    IF actor IS NULL THEN
      RAISE EXCEPTION 'No se encontró al administrador Jorge Condorios para atribuir la carga manual';
    END IF;

    FOREACH num IN ARRAY schools_ LOOP
      INSERT INTO schools(name) VALUES(num) ON CONFLICT(name) DO NOTHING;
    END LOOP;
    FOREACH num IN ARRAY modalities_ LOOP
      INSERT INTO degree_modalities(name,is_active) VALUES(num,true) ON CONFLICT(name) DO NOTHING;
    END LOOP;
    FOREACH num IN ARRAY statuses_ LOOP
      INSERT INTO expedient_statuses(name,is_active) VALUES(num,true) ON CONFLICT(name) DO NOTHING;
    END LOOP;

    FOR idx IN 1..8 LOOP
      doc := 'QA-DOC-' || lpad(idx::text,3,'0');
      mail := 'docente.qa.' || idx || '@example.invalid';
      INSERT INTO teachers(document_number,full_name,email)
        SELECT doc, 'QA FICTICIO - ' || teacher_names[idx], mail
        WHERE NOT EXISTS(SELECT 1 FROM teachers WHERE email=mail);
    END LOOP;

    FOR yr IN 2024..2026 LOOP
      FOR pos IN 1..5 LOOP
        num := 'QA-EXP-' || yr || '-' || lpad(pos::text,3,'0');
        -- Al repetir, conserva los cambios realizados por los evaluadores.
        IF EXISTS(SELECT 1 FROM expedients WHERE number=num) THEN CONTINUE; END IF;
        SELECT id INTO STRICT sid FROM schools WHERE name=schools_[pos];
        SELECT id INTO STRICT mid FROM degree_modalities WHERE name=modalities_[1 + ((pos + yr) % 2)] AND is_active;
        SELECT id INTO STRICT stid FROM expedient_statuses WHERE name=statuses_[pos] AND is_active;
        doc := 'QA-GR-' || yr || '-' || lpad(pos::text,3,'0');
        SELECT id INTO gid FROM graduates WHERE document_number=doc ORDER BY id LIMIT 1;
        IF gid IS NULL THEN
          INSERT INTO graduates(document_number,first_names,last_names,full_name,student_code,school_id,academic_program)
            VALUES(doc,'QA FICTICIO ' || names_[pos],surnames_[pos],
              'QA FICTICIO ' || names_[pos] || ' ' || surnames_[pos],doc,sid,'Pregrado') RETURNING id INTO gid;
        END IF;
        start_ := make_date(yr,2,pos);
        assignment_ := start_ + 15;
        INSERT INTO expedients(number,start_date,graduate_id,modality_id,status_id,degree,observations,created_by,updated_by)
          VALUES(num,start_,gid,mid,stid,'Título profesional',
            'DATOS FICTICIOS DE PRUEBA. Carga QA 2026-12-04.' ||
            CASE WHEN pos=2 THEN ' Pendiente subsanar documento de prueba.' ELSE '' END,actor,actor)
          RETURNING id INTO eid;
        INSERT INTO research_works(expedient_id,work_type,title)
          VALUES(eid,CASE WHEN mid=(SELECT id FROM degree_modalities WHERE name='Tesis') THEN 'TESIS' ELSE 'ARTICULO' END,
            '[QA FICTICIO] ' || titles_[pos] || ' - ' || yr);

        IF pos>=2 THEN
          INSERT INTO resolutions(expedient_id,number,resolution_date,resolution_type)
            VALUES(eid,'QA-RES-ASESOR-' || yr || '-' || pos,assignment_,'ASESOR') RETURNING id INTO advisor_id;
          SELECT id INTO STRICT tid FROM teachers WHERE email='docente.qa.' || (1 + ((pos + yr) % 8)) || '@example.invalid';
          INSERT INTO expedient_advisors(expedient_id,teacher_id,resolution_id,assigned_at)
            VALUES(eid,tid,advisor_id,assignment_);
        END IF;
        IF pos>=3 THEN
          INSERT INTO resolutions(expedient_id,number,resolution_date,resolution_type)
            VALUES(eid,'QA-RES-JURADO-' || yr || '-' || pos,assignment_ + 15,'JURADO') RETURNING id INTO jury_resolution;
          INSERT INTO jury_draws(expedient_id,resolution_id,draw_date)
            VALUES(eid,jury_resolution,assignment_ + 15) RETURNING id INTO draw_id;
          FOR member IN 1..3 LOOP
            -- Tres docentes distintos y diferentes del asesor.
            SELECT id INTO STRICT tid FROM teachers
              WHERE email='docente.qa.' || (1 + ((pos + yr + member) % 8)) || '@example.invalid';
            INSERT INTO jury_members(expedient_id,teacher_id,resolution_id,jury_role)
              VALUES(eid,tid,jury_resolution,roles_[member]);
            INSERT INTO jury_draw_members(jury_draw_id,teacher_id) VALUES(draw_id,tid);
          END LOOP;
          defense_ := CASE WHEN yr=2026 AND pos=3
            THEN (CURRENT_TIMESTAMP AT TIME ZONE 'America/Lima')::date + 14
            ELSE make_date(yr,7,pos) END;
          INSERT INTO defenses(expedient_id,defense_date,result)
            VALUES(eid,defense_,CASE WHEN pos=3 THEN 'Pendiente' ELSE 'Aprobado' END);
        END IF;
      END LOOP;
      IF yr<2026 THEN
        -- Lote de carga SQL ficticia, no se presenta como una importación XLSX.
        INSERT INTO data_imports(file_name,imported_by,total_records,imported_records,rejected_records,observed_records,status)
          SELECT 'QA-CARGA-SQL-HISTORICO-' || yr || '.sql',actor,5,5,0,0,'COMPLETED'
          WHERE NOT EXISTS(SELECT 1 FROM data_imports WHERE file_name='QA-CARGA-SQL-HISTORICO-' || yr || '.sql');
      END IF;
    END LOOP;
END $qa$;

SELECT 'schools' AS tabla,count(*) AS cantidad FROM schools
UNION ALL SELECT 'degree_modalities',count(*) FROM degree_modalities
UNION ALL SELECT 'expedient_statuses',count(*) FROM expedient_statuses
UNION ALL SELECT 'teachers QA',count(*) FROM teachers WHERE email LIKE 'docente.qa.%@example.invalid'
UNION ALL SELECT 'expedients QA',count(*) FROM expedients WHERE number LIKE 'QA-EXP-%'
UNION ALL SELECT 'resolutions QA',count(*) FROM resolutions WHERE number LIKE 'QA-RES-%'
UNION ALL SELECT 'advisors QA',count(*) FROM expedient_advisors a JOIN expedients e ON e.id=a.expedient_id WHERE e.number LIKE 'QA-EXP-%'
UNION ALL SELECT 'jury members QA',count(*) FROM jury_members j JOIN expedients e ON e.id=j.expedient_id WHERE e.number LIKE 'QA-EXP-%'
UNION ALL SELECT 'draws QA',count(*) FROM jury_draws d JOIN expedients e ON e.id=d.expedient_id WHERE e.number LIKE 'QA-EXP-%'
UNION ALL SELECT 'defenses QA',count(*) FROM defenses d JOIN expedients e ON e.id=d.expedient_id WHERE e.number LIKE 'QA-EXP-%'
UNION ALL SELECT 'historical batches QA',count(*) FROM data_imports WHERE file_name LIKE 'QA-CARGA-SQL-HISTORICO-%';
