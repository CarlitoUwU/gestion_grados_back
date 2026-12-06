-- Ejecutar solo en la base de QA después de cargar o simular los demás datos.
-- Este registro permite comprobar CP-RF-GT-12-H sin usar información personal.
INSERT INTO teachers (full_name, email)
SELECT 'QA Docente Sin Participaciones', 'docente.sin.participaciones@example.invalid'
WHERE NOT EXISTS (
    SELECT 1 FROM teachers WHERE email = 'docente.sin.participaciones@example.invalid'
);
