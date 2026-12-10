# Plan — Dec4: endurecimiento (filas abiertas de octubre + dec3-endurecimiento-2)

- Fecha: 2026-12-09 · Repos: PasanakuBackend · Predecesor: `2026-12-09-dec3-endurecimiento-2`
- Resultado observable: cada fila abierta de `2026-10-08-endurecimiento-integral` queda HECHO con salida literal, o BLOQUEADO/DESCARTADO con motivo y simulación de tres niveles (regla 65).
- Kill-test: el stack completo (`despliegue/ensayos/arranque_completo.sh`) no levanta en el contenedor → ninguna fila que lo exija puede pasar a HECHO.

## Alcance
- IN: H3.S1.M4, H12.S1.M2, H12.S1.M4, H14.S1.M1, H14.S1.M4, H14.S1.M5, H16.S1.M2, H17.S7.M3 (plan de origen); H2.S1.M2 de dec3-endurecimiento-2.
- OUT: H15.S1.M1–M5, H16.S1.M3, H16.S1.M4 (decisiones de Pablo, D30/D31: quedan como están); producción, TEST real, despliegues, merge.
- Ambigüedades: ninguna nueva.

## H1 — Intentar el stack completo local
**CA:** Dado el contenedor, cuando se corre el arranque completo, entonces hay 8 servicios + gateway sanos o queda la causa documentada.
**DoD:** salida literal en `evidencia/`. **Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Levantar Docker y el compose completo | servicios `healthy` | `docker ps` pegado | HECHO · 15 servicios + Kong healthy, `evidencia/H1.S1.M1-docker-ps.txt` |
| H1.S1.M2 | Cerrar las filas que el stack destraba | cada fila HECHO o simulada 65 | salida en `evidencia/` | A MEDIAS · el arnés H14 está obsoleto (ADR-056); ninguna fila de origen cerró. Ver REPORTE · dec8-lote3 2026-12-10: sin cambios: lo que falta exige Flutter 3.44.8, navegador y lector de pantalla (no hay en este contenedor) y reescribir el arnes `despliegue/ensayos/integracion/*` al modelo de cobertura vigente (ADR-056); ver REPORTE · **dec9 lote7 (2026-12-10):** sin cambio: exige Flutter 3.44.8, navegador y lector de pantalla (no hay) y reescribir el arnés `despliegue/ensayos/integracion/*` al modelo ADR-056. TEST: corrida en el host con Flutter, que lo ejecuta el orquestador. Sigue A MEDIAS. |
