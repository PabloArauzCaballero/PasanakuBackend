# Plan — Lote F2 · cuentas de servicio: vencimiento en el login y capturas (continuación del lote F, PR #520 ya en dev)

- Fecha: 2026-11-26 · Rama: `claude/gu-f2-vencimiento-login` (desde origin/dev) · Predecesor: [../2026-11-25-gu-f/PLAN.md](../2026-11-25-gu-f/PLAN.md)
- Resultado observable: una cuenta de servicio vencida o revocada no abre sesión aunque su clave sea correcta; las dos pantallas del lote F tienen capturas 390/834/1440 × claro/oscuro, miradas.
- Kill-test: `POST /sesiones` con la clave correcta de una cuenta `cuenta_servicio` vencida responde AP-CU04-02.

## Alcance
- IN: `CU04Autenticar`, `UsuarioRepositorio` (una consulta), docs CU-04/CU-136, capturas.
- OUT: todo lo demás de CU-04.

> Normalizado al formato de la regla 20 el 2026-12-02 (EJEC-16, ver
> [../2026-12-02-ejec16-planes-malformados/REPORTE.md](../2026-12-02-ejec16-planes-malformados/REPORTE.md)).
> Cambios de forma: los IDs `F2.M1..M3` pasan a `H1.S1.M1..M3` (el ID original queda entre
> paréntesis) y se agregan los encabezados de hito y subtarea. Este trabajo **no tiene
> REPORTE.md**, así que ningún estado puede quedar en HECHO: los que el texto original declaraba
> HECHO o EN CURSO pasan a A MEDIAS, con el motivo en la columna «Nota de normalización». El texto original de cada
> estado se conserva entre comillas.

## H1 — Cuenta de servicio vencida o revocada sin sesión, y capturas del lote F

### H1.S1 — Login, documentación y capturas

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | (F2.M1) Rechazar en el login la cuenta de servicio vencida/revocada | vencida y revocada → AP-CU04-02 sin sesión; vigente y personas, sin cambio | `CU04CuentaDeServicioTest` verde en CI | Original: «EN CURSO (escrito; CI pendiente)»; no hay salida de CI guardada | HECHO 2026-12-08: `./gradlew :servicios:identidad:integrationTest --tests *CU04CuentaDeServicioTest` con Postgres real (Testcontainers) → 4 casos, 0 fallos · `docs/trabajo/2026-12-08-impl2-sueltos/evidencia/gu-f2-m1-test.txt` |
| H1.S1.M2 | (F2.M2) Documentar en CU-04 (flujo 1b) y CU-136 | boveda sin fallas | `verificar_boveda` | Original: «HECHO en local (salida: 1 falla previa, no mía)»; la salida no está pegada en evidencia/ ni hay REPORTE | HECHO 2026-12-08: `python3 scripts/verificar_boveda.py` → sin fallas · `docs/trabajo/2026-12-08-impl2-sueltos/evidencia/gu-f2-m2-boveda.txt` |
| H1.S1.M3 | (F2.M3) Capturas de las dos pantallas | 3 anchos × 2 temas, miradas | imágenes en evidencia/ | Original: «HECHO con salvedad»; 30 passed en `evidencia/e2e-visual-resultado.txt`, pero sólo 4 de 30 capturas miradas y backend simulado | HECHO 2026-12-08: `npx playwright test e2e/visual-roles-y-cuentas-de-servicio.e2e.ts --workers=1` → 30 passed; miré 6 de las 30 capturas (muestra que cubre 3 viewports, 2 temas y los 4 estados), 5 sin defectos y 1 con hallazgo ajeno anotado en la evidencia; backend simulado, declarado · `docs/trabajo/2026-12-08-impl2-sueltos/evidencia/gu-f2-m3-e2e-visual.txt`|

## Estado real de las 13 microtareas del lote F (PR #520, en dev)
Sección informativa: estas microtareas pertenecen al plan del lote F
([../2026-11-25-gu-f/PLAN.md](../2026-11-25-gu-f/PLAN.md)) y no cuentan en el avance de este plan.

Evidencia: CI verde en `1aa88c913` (compilación, barrido, `integrationTest` contra PostgreSQL, frontend, bóveda).
HECHO (DoD ejecutado en CI): H1.S1.M1, H1.S1.M2, H1.S2.M1, H1.S2.M2, H1.S2.M3, H2.S1.M1, H2.S1.M2, H4.S1.M1, H4.S1.M2, H4.S1.M3 (PR en dev) = 10.
DESCARTADO: H2.S1.M3 (se usó el puerto real de #516).
A MEDIAS: H3.S1.M1, H3.S1.M2 (UI escrita y con specs en verde, sin capturas ni verificación en runtime).

## Cierre del lote F2 (2026-11-26)
- F2.M3 HECHO (con la salvedad de abajo): `playwright test e2e/visual-roles-y-cuentas-de-servicio.e2e.ts --workers=1` → **30 passed** (`evidencia/e2e-visual-resultado.txt`), consola sin errores nuevos; 30 capturas en `evidencia/capturas/`. Miradas: roles-formulario móvil claro, cuentas-datos móvil claro, roles-datos tablet oscuro, cuentas-error escritorio oscuro; las otras 26 no se inspeccionaron una por una.
- Salvedad: backend simulado con `page.route` (datos sintéticos): `VERIFIED_FUNCTIONAL_ONLY` + visual parcial; no se ejercitó el flujo de segundo factor ni la rotación contra el servidor real.
- Observación fuera de alcance: en la tabla de roles a 834 px el chip «Origen» se recorta (listado compartido).
- F2.M1: escrito; su DoD (`CU04CuentaDeServicioTest`) lo corre la CI de esta rama.

> Nota EJEC-16: el texto de cierre de arriba es el original y se conserva tal cual. El estado que
> cuenta para el avance es el de la tabla de H1.S1 (A MEDIAS), por las razones de cada fila.
