# Datos ficticios para pruebas

Carga ejecutada el 4 de diciembre de 2026 mediante Neon SQL Editor.
Proyecto `grados-titulos`, rama `production`, base `neondb`.
Script: `scripts/seed_qa.sql`. No es una migración automática.

## Contenido comprobado en la base

| Registro | Cantidad |
| --- | ---: |
| Escuelas | 5 |
| Modalidades activas | 2 |
| Estados activos | 5 |
| Docentes ficticios con historial | 8 |
| Graduandos y expedientes ficticios | 15 |
| Resoluciones | 21 |
| Asesorías | 12 |
| Miembros de jurado | 27 |
| Sorteos con tres docentes | 9 |
| Sustentaciones aprobadas | 6 |
| Sustentaciones pendientes | 3 |
| Lotes históricos de carga SQL | 2 |

Los docentes tienen nombres que comienzan por `QA FICTICIO`, documentos
`QA-DOC-*` y correos `docente.qa.*@example.invalid`. No son cuentas de acceso.
Los graduandos tienen documentos y códigos `QA-GR-*` y nombres de prueba.

## Casos disponibles

Por cada año 2024, 2025 y 2026 existen cinco expedientes:

| Sufijo de QA-EXP-AAAA-NNN | Escuela | Estado | Datos académicos |
| --- | --- | --- | --- |
| 001 | Administración | Registrado | Sin asignaciones, disponible para edición y altas académicas |
| 002 | Economía | Observado | Asesor y resolución; observación de prueba |
| 003 | Educación | En trámite | Asesor, jurado, sorteo y sustentación pendiente |
| 004 | Ingeniería Civil | Sustentado | Asesor, jurado, sorteo y sustentación aprobada |
| 005 | Ingeniería de Sistemas | Completado | Asesor, jurado, sorteo y sustentación aprobada |

Las modalidades Tesis y Artículo de investigación alternan entre expedientes.
`QA-EXP-2026-003` tiene una sustentación pendiente programada a 14 días de la
fecha de carga. Las otras fechas permiten probar reportes de 2024, 2025 y 2026.
Cada jurado tiene Presidente, Secretario y Vocal distintos, sin incluir al asesor.

## Consulta histórica

El backend dispone de `/api/v1/data-imports`, vista previa XLSX y confirmación.
Los dos lotes `QA-CARGA-SQL-HISTORICO-2024.sql` y
`QA-CARGA-SQL-HISTORICO-2025.sql` documentan cinco expedientes ficticios cada uno.
Son cargas manuales SQL, no evidencia de haber probado la importación de XLSX.
La carga está atribuida al administrador existente Jorge Condorios.

## Verificación realizada

El script se ejecutó dos veces: las cantidades permanecieron iguales.
Se comprobaron los catálogos y el trabajo de los 15 expedientes, los tres cargos
distintos en cada jurado, la separación entre asesor y jurados, historial para
los ocho docentes, seis resultados aprobados y tres pendientes, y cobertura de
tres años, cinco escuelas, dos modalidades y cinco estados.

La carga no cambia el código del formulario ni las reglas OAuth. La presencia de
estos registros en la interfaz y la conexión efectiva de la API a esta rama deben
comprobarse recargando el despliegue con una sesión autorizada.
Las resoluciones no incluyen PDF adjunto: quedan disponibles para probar su carga.

## OAuth

Esta carga no habilita un entorno para alterar respuestas OAuth. La cancelación
de Google puede comprobarse con el inicio de sesión normal; las respuestas
manipuladas deben probarse en el entorno de pruebas y fixtures existentes, sin
modificar la validación del despliegue.
