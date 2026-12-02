# Plan — REV-3: revisión estricta de EJEC-3 (app móvil, ciclo central)

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend (solo `docs/trabajo/2026-12-01-rev3-movil/`) · Predecesor: EJEC-3 (`claude/mvp-ejec3-movil-ciclo` @ 90a39346), REV-UX-1
- Resultado observable: la orquestadora recibe un INFORME con veredicto por ítem, hallazgos R3-NN con severidad, archivo:línea/captura, reproducción y corrección, y el estado real de los 26 hallazgos UX.
- Kill-test: un hallazgo sin captura o sin salida reproducible; o un gate declarado PASS sin su salida.

## Alcance
- IN: revisar diff vs `origin/dev`; reproducir gates; recorrer la app web en Chromium contra el simulado + doble de red; capturas; informe.
- OUT: corregir código de producto (prohibido por el encargo); backend; paquete de diseño.
- Ambigüedades: «stack real si podés» → se intentó (dockerd arranca) y se declaró BLOCKED por costo/alcance del script de otra rama; lo que aportaba se verificó estáticamente y con un doble de los tres niveles (simulacion-65: correcto = cuota/cobro válidos; límite = pagada, neto cero, sin turno, pendiente sin campo; inválido = 404 AP-VAL-05, 503, 403, 422).

## H1 — Informe REV-3 entregado
**CA:** Dado el encargo, cuando la orquestadora abre `INFORME.md`, entonces encuentra veredicto por ítem 1–9 con evidencia y hallazgos con severidad.
**DoD:** archivos en disco + push a `claude/mvp-rev3-movil` + mensaje a la orquestadora.
**Estado:** HECHO

### H1.S1 — Reproducción y recorrido
**CA:** gates y recorrido con salida literal. **DoD:** `evidencia/gates.txt`, `evidencia/recorrido-web.txt`, capturas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Diff vs alcance | lista de rutas fuera de alcance = ∅ | `git diff --name-only origin/dev...HEAD` + regenerar clientes y `git status` limpio | HECHO |
| H1.S1.M2 | Gates (analyze, format, verificador, test:front) | los cuatro con EXIT=0 | ver `evidencia/gates.txt` | HECHO |
| H1.S1.M3 | App web + ≥25 capturas miradas | ≥25 PNG en 4 anchos × 2 temas con estados | `node evidencia/arnes/cap.js lote*.json` → 147 PNG | HECHO |
| H1.S1.M4 | Dinero (double, moneda, URL, bloqueo, clave) | salida de POST con claves | `recorrido-web.txt` | HECHO |
| H1.S1.M5 | Stack real | recorrido contra 11+ servicios | `ciclo_central_stack.sh` | BLOQUEADO — simulación de los tres niveles declarada arriba (simulacion-65); contra el real queda sin ejecutar |
| H1.S1.M6 | Informe + PLAN/REPORTE + push + mensaje | archivos y push | `git push -u origin claude/mvp-rev3-movil` | HECHO |
