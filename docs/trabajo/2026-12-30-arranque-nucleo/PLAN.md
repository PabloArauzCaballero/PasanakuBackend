# Plan — nucleo-financiero queda listo sin esperar el relleno de indicadores

- Fecha: 2026-12-30 · Rama: `claude/f1-arranque-nucleo-20261230` · Predecesor: fondo separado (#1275)
- Resultado observable: en TEST el servicio responde «listo» al terminar de arrancar, aunque el relleno siga.
- Kill-test: con un calculador que no termina, el contexto no publica `ACCEPTING_TRAFFIC`.

## Alcance
- IN: `comun-mensajeria` (disparo del relleno), su prueba, dos marcas en la guía y el reporte del modelo A.
- OUT: límite del healthcheck, cálculo de los indicadores, otras tareas de arranque (solo se anotan).

## H1 — El relleno no retiene el arranque
**CA:** Dado un relleno configurado, cuando el servicio arranca, entonces queda listo sin esperarlo, el disparo diario no corre
encima y al apagar no empieza otro periodo.
**DoD:** `RellenoAlArrancarRepositorioTest` rojo antes y verde después; suite de `comun-mensajeria` y de indicadores de `nucleo-financiero`.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir la causa | la prueba falla sin el cambio | `:plataforma:comun-mensajeria:test` | HECHO |
| H1.S1.M2 | Relleno en hilo propio, con candado y parada | 3/3 | el mismo | HECHO |
| H1.S1.M3 | Revisar otras tareas de arranque | anotadas en el reporte | búsqueda en el código | HECHO |
| H1.S1.M4 | Marcar lo no probado del modelo A | guía y reporte lo dicen | `grep "sin prueba"` | HECHO |
