# Plan — Verificaciones en vivo en TEST que la nube no puede hacer

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (solo docs/evidencia) · Predecesor: #766 (cierre de los planes sueltos de octubre)
- Resultado observable: las verificaciones en vivo que #766 dejó como «DECISION_REQUIRED» quedan ejercitadas contra TEST, con las cuentas sintéticas (OP, A) y con evidencia sin datos personales.
- Kill-test: la llamada o la captura en TEST no muestra lo que pide el CA de la microtarea original.

## Alcance
- IN: grupos-en-backoffice H1.S3.M3 · rediseno-backoffice-al-repo-desplegado H1.S2.M3 · catalogo-de-metadata H4.S1.M1 · foto-de-perfil H1.S3.M2 · admision-directa-backoffice H3.S1.M2. Cada fila original se actualiza con su evidencia.
- OUT: cambios de código de producto. Si una verificación falla, se registra el bug y la fila queda A MEDIAS.
- Ambigüedades: #766 las marcó DECISION_REQUIRED («¿autorizás…?»), pero no son decisiones de negocio sino acceso a TEST, que esta sesión tiene (regla 65). Supuesto: alcanza la autorización permanente de Pablo para trabajar contra TEST. Si muta datos, es solo con las cuentas sintéticas y se revierte cuando se puede.

## H1 — Verificaciones en vivo
**CA:** Dado TEST en `origin/test`, cuando se ejercita cada camino con las cuentas sintéticas, entonces se observa lo que pide cada CA original.
**DoD:** evidencia por microtarea en `evidencia/`, credenciales nunca impresas.
**Estado:** HECHO

### H1.S1 — Backoffice y app
**CA:** como arriba. **DoD:** como arriba. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Grupos en el backoffice de TEST (grupos H1.S3.M3) | `/grupos` como OP lista grupos reales: API 200 con ≥1 fila y la tabla visible | script de Playwright contra TEST → captura + estado/cantidad de la API | HECHO — `GET /api/v1/grupos/backoffice 200`, 3 grupos reales en la tabla (`evidencia/H1.S1.M1-M2.txt`, `H1.S1.M1-grupos-test.png`) |
| H1.S1.M2 | Menú del backoffice desplegado (rediseno H1.S2.M3) | Menú lateral fijo con íconos visible en TEST | captura del tablero en TEST | HECHO — menú lateral fijo con íconos, sin «Inicio» ni botón de plegar (`evidencia/H1.S1.M1-M2.txt`, `H1.S1.M2-tablero-test.png`) |
| H1.S1.M3 | Catálogo de datos: cambiar el estado de una ficha persiste (metadata H4.S1.M1) | Tras recargar se ve el estado nuevo y la base lo tiene; se revierte después | script + consulta a `auditoria.ficha_gobierno_tabla` | HECHO — PUT 200; tras recargar «Necesita revisión»; base NECESITA_REVISION v1; revertido a DETECTADA v2 (`evidencia/H1.S1.M3-ficha.txt`) |
| H1.S1.M4 | Foto de perfil real (foto H1.S3.M2) | PUT y GET con bytes iguales; `url_avatar` es una clave; sin sesión 401; otro tipo 422 | script con la cuenta A → salidas | HECHO — PUT 204, GET con bytes iguales, 401 sin sesión, 422 AP-DOM-01 con otro tipo, `url_avatar` = clave s3:// (`evidencia/H1.S1.M4-foto.txt`) |
| H1.S1.M5 | Admisión directa resuelta en TEST (admision H3.S1.M2) | Una solicitud PENDIENTE sintética se abre y se resuelve; la base registra la decisión | script + consulta | HECHO — solicitud sintética PENDIENTE rechazada desde /admisiones: POST /decision 200, base RECHAZADA con revisor (`evidencia/H1.S1.M5-admision.txt`, `H1.S1.M5-solicitud-resuelta.png`) |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Mutar datos compartidos de TEST | Otros E2E ven datos distintos | Solo datos sintéticos; el cambio de estado de la ficha se revierte; la admisión se hace sobre una solicitud sintética |
