# Plan — dec3 alta-atlas: recorridos de la app móvil contra el stack local

- Fecha: 2026-12-09 · Repos afectados: este (solo docs/evidencia) · Predecesor: `2026-10-11-alta-atlas-sesion-premium`, `2026-09-30-portar-comportamiento-atlas`, `2026-10-24-recorrido-real-local`
- Resultado observable: la app Flutter (compilada para web, única plataforma disponible en el contenedor) corre contra el stack local completo y cada fila queda con su recorrido, captura y trace, o con su bloqueo y simulación declarados.
- Kill-test: `flutter build web` de `apps/movil` falla, o el login contra `identidad` local no devuelve sesión.

## Alcance
- IN: filas H10.S2.M1–M5, H2.S1.M1, H6.S3.M8 (alta-atlas); H1.S1.M4 (portar-atlas); H2.S2.M2 (recorrido-real-local). H6.S2.M3 es de Pablo: no se toca.
- OUT: TEST/producción, merge, despliegues, teléfono real, AVD (no hay Android SDK ni KVM), cámara real.
- Ambigüedades: ninguna nueva. Supuesto: Flutter web ≠ Android; lo que dependa de cámara, push o perfil de rendimiento en gama media no se cierra por web.
- Entorno: Flutter 3.44.8 instalado en `/opt/flutter-sdk` (mismo que el CI); sin Android SDK; sin GTK dev.

## H1 — Recorridos de la app contra el stack local
**CA:** Dado el stack local completo, cuando se recorre cada fila con la app web, entonces queda captura/trace en `evidencia/` y el estado refleja lo realmente observado.
**DoD:** salidas pegadas en `evidencia/`; `python3 .claude/hooks/plan_status.py --path <este PLAN>`.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Stack local arriba (levantar.sh) + `flutter build web` | los 8 servicios UP y el build sale 0 | `evidencia/stack.txt`, `evidencia/build-web.txt` | HECHO |
| H1.S1.M2 | H10.S2.M1 sin sesión → login (enlace profundo web) | URL interna sin sesión termina en ingreso | captura + trace | HECHO |
| H1.S1.M3 | H2.S1.M1 tabla pantalla·acción·texto·código·HTTP (alta, ingreso, contraseña mala) | tabla completa con HTTP real | `evidencia/h2-s1-m1-tabla.md` | HECHO |
| H1.S1.M4 | H10.S2.M2 alta completa | fases 1–4 hasta el límite de la cámara | captura por fase | A MEDIAS · **dec8 lote6 (2026-12-10):** re-evaluada, sin cambio de estado: exige cámara real; no hay doble válido (regla 65: no se presenta cifra ni captura de sustituto). Queda A MEDIAS con las cuatro respuestas ya escritas arriba. |
| H1.S1.M5 | H10.S2.M3 sesión 20 min | sin expulsión, renovación vista en red | trace + log de red | HECHO |
| H1.S1.M6 | H10.S2.M4 candado | 30 s sin candado, 70 s con candado, 5 min quieta con candado | trace | A MEDIAS · **dec8 lote6 (2026-12-10):** re-evaluada, sin cambio de estado: exige arranque en frío nativo; no hay doble válido (regla 65: no se presenta cifra ni captura de sustituto). Queda A MEDIAS con las cuatro respuestas ya escritas arriba. · **dec9 lote3 (2026-12-10):** sin cambio: exige arranque en frío nativo en dispositivo |
| H1.S1.M7 | H10.S2.M5 cerrar sesión y entrar con otra cuenta | sin rastro de la primera | captura | HECHO |
| H1.S1.M8 | H6.S3.M8 rendimiento gama media | captura overlay en Android gama media | — | A MEDIAS · **dec8 lote6 (2026-12-10):** re-evaluada, sin cambio de estado: exige Android de gama media; no hay doble válido (regla 65: no se presenta cifra ni captura de sustituto). Queda A MEDIAS con las cuatro respuestas ya escritas arriba. |
| H1.S1.M9 | H1.S1.M4 portar-atlas (HECHO, h1-s1-m4.md) y H2.S2.M2 recorrido-real-local (A MEDIAS: sin avance, backoffice no servido) | capturas 3 viewports claro/oscuro y rutas | capturas | A MEDIAS · **dec8 lote6 (2026-12-10):** re-evaluada, sin cambio de estado: exige backoffice servido y capturas en los tres viewports; no hay doble válido (regla 65: no se presenta cifra ni captura de sustituto). Queda A MEDIAS con las cuatro respuestas ya escritas arriba. · **dec9 lote3 (2026-12-10):** sin cambio. TEST: backoffice servido y capturas en 3 viewports claro/oscuro desde el host |
| H1.S1.M10 | REPORTE.md, gates, PR a dev | PR abierto | `gh api` | HECHO |
