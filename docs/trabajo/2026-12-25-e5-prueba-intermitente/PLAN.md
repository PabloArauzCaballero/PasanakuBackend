# Plan — Prueba intermitente de avisos entre réplicas

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-e5-soporte`
- Resultado observable: `CU153DosReplicasTest` y `AvisosDeSoporteResilienciaTest` dan lo mismo con cualquier carga y cualquier orden de clases.
- Kill-test: correr las dos clases con miles de eventos ajenos ya en la cola de salida.

## Alcance
- IN: las tres clases de prueba de `conversaciones/tiempo_real` que usan el relevo.
- OUT: el relevo de producción, tiempos de espera y reintentos (no se tocan).
- Ambigüedades registradas: ninguna.

## H1 — La causa está demostrada y corregida
**CA:** Dado que otras pruebas dejaron eventos sin publicar, cuando corren estas clases, entonces no dependen de cuánto tarde en vaciarse esa cola.
**DoD:** rojo con siembra, verde con la misma siembra, suite del módulo en verde con carga.
**Estado:** HECHO

### H1.S1 — Diagnóstico y arreglo
**CA:** igual al del hito. **DoD:** igual al del hito. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir | Con 6000 eventos ajenos las dos clases fallan | `integrationTest --tests '*DosReplicas*' --tests '*AvisosDeSoporteRes*'` → FAILED | HECHO |
| H1.S1.M2 | Apartar lo ajeno al empezar la clase | Con la misma siembra pasan | mismo comando → SUCCESSFUL | HECHO |
| H1.S1.M3 | Regresión del módulo con carga | Ninguna falla | `:servicios:conversaciones:integrationTest --rerun` → 0 fallas | HECHO |
