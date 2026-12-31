# Plan — Captura intermitente en las pruebas de la web

- Fecha: 2026-12-31 · Predecesor: `2026-12-25-s5-kong-intermitente`
- Resultado observable: `page.screenshot` deja de fallar de a ratos en la CI, sin reintentos.
- Kill-test: la misma medición falla con la espera puesta.
- Hechos: en las tres trazas guardadas (artefactos 16236043049, 16370379924 y 17820696075) la captura sale entre 15 y 72 ms después de `setViewportSize`.
- Hipótesis, sin confirmar: el navegador todavía no dibujó un cuadro del tamaño nuevo.

## Alcance
- IN: medición en Linux y el apoyo que saca capturas. OUT: reintentos, plazos y las pantallas.

## H1 — Causa y arreglo
**CA:** Dada una captura después de cambiar el tamaño, cuando la máquina está cargada, entonces no falla. **DoD:** medición con y sin espera. **Estado:** A MEDIAS (la causa no está demostrada: la comparación justa no es concluyente)

### H1.S1 — Medir y corregir
**CA:** igual al del hito. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir la falla en Linux con carga | Falla al menos una vez sin la espera y ninguna con ella | `evidencia/medicion.txt` | HECHO |
| H1.S1.M2 | Esperar el cuadro del tamaño nuevo antes de capturar | Los apoyos comunes, por donde pasaron las fallas de la CI, esperan el dibujo | pruebas de pantalla de la web y el backoffice | HECHO — CI 52913103627 (44c33b25fb): web 61/61 y backoffice 6 + 832 + 818 en verde (`evidencia/ci-52913103627.txt`) |
