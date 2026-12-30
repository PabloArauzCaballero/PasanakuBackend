# Plan: rescate de E17

- Fecha: 2026-12-27. Repos: PasanakuBackend. Predecesor: 2026-12-27-cierre-ramas. Base: septima cbd97b840f.
- Resultado observable: lo que E17 termino y no entro queda en `claude/f1-cierre-e17-20261227`; la app consulta la medida sobre la cuenta contra un servidor que la tiene.
- Kill-test: `python3 scripts/verificar_rutas_llamadas.py` sale con 1.
- OUT: pedir codigo para pagar la cuota con saldo o comprar entre personas (decision del dueno); 1e8b4b37d, 3e5991fe2, f4ba6eaa7, 0c9c8e696.
- Ambiguedad: 4aed5820d5 y 4ba828d9b6 traen una excepcion de firma PAGO_CUOTA; se omite al portarlos.

## H1: rescatar lo que falta (ver CLASIFICACION.md)
CA: cada FALTA queda traida con su prueba o declarada pendiente. DoD: pruebas del servicio tocado en verde.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ruta `medidas-cuenta/mia` en identidad | La titular ve su medida | `gradlew :servicios:identidad:{test,webTest} --tests '*CU134*' --tests '*ParticipantesWebTest'` | HECHO |
| H1.S1.M2 | Guion de rutas llamadas sin contrato | Marca la que falte | `python3 scripts/verificar_rutas_llamadas.py` | HECHO |
| H1.S1.M3 | Doble de la app con los campos del contrato | Sus pruebas pasan | `flutter test test/cuenta_suspendida` | HECHO |
| H1.S2.M1 | Textos para la persona y desde cuando queda avisada | Segun E17 | `gradlew :servicios:identidad:test` | HECHO |
| H1.S2.M2 | Plazos en hora de Bolivia y recalculo | Segun E17 | igual | HECHO |
| H1.S3.M1 | Tope de correos por red al entrar y recuperar | Segun E17 | igual | HECHO |
| H1.S3.M2 | Busqueda de personas fuera de la direccion | Segun E17 | pruebas de identidad y grupos | HECHO |
| H1.S4.M1 | Permisos, segunda persona y bandeja | Segun E17 | suites de los servicios tocados | A MEDIAS: anda la segunda persona de CU34 y CU95 y, desde 2026-12-30, el oficial sin funciones operativas por permisos (`CU49FuncionesOperativasTest`, suites de `cumplimiento` 0 fallos). Faltan los commits `593a0fb7ae` (choca con permisos decididos después, p. ej. `REPUTACION_CALCULAR`), `75d0bf8729` (es de `aportes`, otro lote), `8971ec12dd`, `f4d6366e83`, `9aa67b91a3` y `d840bcd1b1` (dependen entre sí y de `aportes`; 8 a 56 conflictos cada uno) |
| H1.S4.M2 | Cuotas: motivo al generar a mano y cobro automatico | Segun E17 | suites de aportes y grupos | HECHO |
