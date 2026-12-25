# Plan — Revocación de sesiones en TEST

- Fecha: 2026-11-25 · Repos afectados: PasanakuBackend (`plataforma/comun-web`, `despliegue/TEST.md`) · Predecesor: ninguno declarado
- Resultado observable: la validación de sesiones se mantiene cerrada durante la carga inicial de Kafka.
- Kill-test: no declarado en el plan original.

> Normalizado al formato de la regla 20 el 2026-12-02 (EJEC-16, ver
> [../2026-12-02-ejec16-planes-malformados/REPORTE.md](../2026-12-02-ejec16-planes-malformados/REPORTE.md)).
> Solo cambió la forma: textos de microtareas, CA, DoD y estados son los del plan original.
> Los estados HECHO se respaldan en `evidencia/gradle.txt` (46 pruebas, 0 fallos) y en el
> commit `ebfa22c67` que versiona el runbook `despliegue/TEST.md`.

## H1 — Mantener la validación de sesiones cerrada durante la carga inicial de Kafka

### H1.S1 — Corregir la disponibilidad de la lista

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Distinguir un tema ausente de uno existente sin registros | Ausente implica lista no disponible; existente y vacío permite declararla al día | Prueba unitaria de ambos estados y del redescubrimiento | HECHO |
| H1.S1.M2 | Evitar que un error de decodificación copie datos del mensaje a los logs | Nombre del tema, partición y offset identifican el incidente | Prueba existente de lectura tras un mensaje ilegible | HECHO |

### H1.S2 — Preparar la comprobación en el entorno real

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Documentar el arranque con el tema provisionado y la prueba con dos sesiones | Un operador puede diferenciar un fallo general de un rechazo por revocación | Runbook versionado con SHA, estado, tiempo y reinicio | HECHO |
