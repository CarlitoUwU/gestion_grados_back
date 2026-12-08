# Correcciones QA — 7 de diciembre de 2026

## Reglas corregidas

- Nombres y apellidos: máximo 300 caracteres en conjunto, incluido el espacio entre ambas partes. La API conserva los límites de 150 por campo cuando se envían separados y admite 300 en `fullName`.
- Se rechazan números y símbolos como `12345 ##`. Se admiten letras Unicode, tildes, espacios, apóstrofes y guiones. La validación se aplica al crear y editar, tanto en el formulario como en las rutas de graduandos y expedientes.
- Sorteos: `GET /reports/draws` admite `semester=1` (enero–junio) y `semester=2` (julio–diciembre), combinado con año y escuela. Usa la fecha del sorteo. El frontend incluye el selector, lo limpia y registra el filtro en Excel.
- Trabajos sustentados: un trabajo ausente o con título vacío se muestra como **Sin título**. El expediente se conserva en el reporte.

## Datos cargados y verificados en Neon

Proyecto `grados-titulos`, rama `production`, base `neondb`. Carga manual mediante SQL Editor; script reproducible `scripts/seed_qa_casos_limite.sql`.

| Caso | Registro | Verificación en base |
| --- | --- | --- |
| CP-RF-GT-12-H | Docente ID 9, Núñez Cutipa, Pedro | 0 asesorías, 0 jurados, 0 sorteos |
| Sustentado sin título | QA-EXP-2026-SIN-TITULO | Estado Sustentado; sustentación 2026-11-30, Aprobado; sin fila de trabajo de investigación |

Son registros ficticios identificados con documentos QA y correos `example.invalid`; no crean cuentas de acceso. La carga es atómica e idempotente y no modifica expedientes anteriores.

## Verificación de código

- Frontend: `npm run check` correcto (ESLint, TypeScript y compilación Vite).
- Dos pruebas de validación frontend correctas: 300/301 caracteres y letras/símbolos.
- Compilación Java 25 correcta. `ExpedientWorkflowTest`: 12 pruebas correctas sobre H2 aislado, ejecutadas con JUnit Platform directamente, dependencias locales y Mockito como agente. Gradle no pudo conectarse a su proceso auxiliar en este entorno.
- Se amplió la prueba de interfaz de reportes para semestre, combinación con año/escuela y limpieza. La ejecución de navegador no concluyó porque no respondió la comprobación del servidor local; no se presenta como aprobada.

## Estado del despliegue

Los dos registros anteriores están guardados en Neon. Las correcciones de código están locales y **no se han publicado**. La consulta Git a GitHub falló con `getaddrinfo() thread failed to start`. Render mostraba como versión activa `d8e9918` antes de estas correcciones. Se requiere publicar ambos repositorios y desplegar las versiones nuevas para confirmar los cambios de código en la web pública.
