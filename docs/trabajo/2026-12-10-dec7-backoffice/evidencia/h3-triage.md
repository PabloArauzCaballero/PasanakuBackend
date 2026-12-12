# H3.S1.M1 — re-triage de las filas abiertas (2026-12-10, dec7)

Método: lectura de cada fila contra el estado de la rama (`origin/pablo/tren2-20261210` + dec6 + `origin/dev`). Lectura, no ejecución.

| Fila | Estado | Causa actual | Quién la destraba |
|---|---|---|---|
| 10-24 H1.S1.M2, H1.S1.M3, H6.S1.M3 | A MEDIAS | corrida real contra TEST con la credencial y el 2.º factor del operador de TEST; cerradas contra el doble en tres niveles | Pablo (en persona/TEST) |
| 10-24 H2.S0 y H2.S1–S10 | A MEDIAS / TODO | recorrido con captura de `loading`/`resolved`, viewports y temas inspeccionadas: exige el stack de 17 servicios y navegador; no levantado en esta sesión | trabajo de ejecución, no decisión; queda para la próxima corrida |
| 10-16 carril-a H7.S5.M2 | A MEDIAS | 6 de 30 filas cerradas en dec7 (más 2 de dec4 y 4 previas); el resto, fila por fila en `h1-diseno.md` | trabajo de ejecución + política `INSERT` de sistema (por modelo) |
| dec4 H1.S4.M3 | A MEDIAS | pantalla «Sistemas → Tráfico» en navegador contra Prometheus real | trabajo de ejecución (stack completo) |
| dec5 H1.S2.M1 | A MEDIAS | contrato versionado de `cumplimiento` (cuatro ojos del token) y controles regulatorios | trabajo de ejecución; la no objeción es `DECISION_REQUIRED` de cumplimiento (Pablo) |
| dec3-cierres H1.S1.M6, M7, M8 | A MEDIAS | contraer→retirar (destructivo), firma D32 y decisión CU-69 (Pablo), intermitente sin demostrar | Pablo / traza del CI |
| dec3-cierres-2 H1.S1.M3, M4 | A MEDIAS | son triage de las anteriores; siguen igual | las de arriba |
| 10-16 tableros-por-rol, 10-17 acceso-por-correo | sin filas propias abiertas | H6.S3.M4 se sigue por dec4 H1.S4.M3 | — |
