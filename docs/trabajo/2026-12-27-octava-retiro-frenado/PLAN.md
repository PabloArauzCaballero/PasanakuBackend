# Plan — octava: recorrido del retiro de un negocio frenado

- Fecha: 2026-12-27 · Rama: local `claude/f1-erp-octava-20261227` · Predecesor: `2026-12-27-avisos-erp-y-huella`
- Resultado observable: con la pila completa local, un negocio frenado no puede sacar su plata y uno libre sí llega a pedirla.
- Kill-test: pedir el retiro de un negocio frenado y que se acepte.

## Alcance
- IN: pila local desechable con datos sintéticos; guion del recorrido; evidencia.
- OUT: archivos compose, TEST, producción, proveedor del banco.
- Las banderas de retiros se pasan solo por línea de comandos a un contenedor desechable. No significa que el dictamen exista.

## H1 — Recorrido del retiro frenado
**CA:** Dado un negocio con saldo y frenado, cuando pide un retiro, entonces se rechaza y no sale plata.
**DoD:** salida del guion pegada en `evidencia/`, y la pila borrada. **Estado:** HECHO

### H1.S1 — Pila y recorrido
**CA:** el de H1. **DoD:** el de H1. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pila completa arriba | servicios sanos | `ciclo_central_stack.sh` | HECHO |
| H1.S1.M2 | Negocio sintético con saldo y cuenta de cobro | puede pedir un retiro estando libre | guion | HECHO |
| H1.S1.M3 | Frenado: pedir retiro se rechaza | código de rechazo y sin orden | guion | HECHO |
| H1.S1.M4 | Publicidad apagada: tampoco sale | rechazo | guion | HECHO |
| H1.S1.M5 | Pila borrada | sin contenedores ni volúmenes | `--bajar` | HECHO |

### Contrato simulado mientras la pila se levanta (no reemplaza el recorrido)
Contrato: antes de cada salida de plata, nucleo pregunta a publicidad si el negocio está frenado. Publicidad es un **doble**
(`FrenoPorHttpTest`, corridas en `../2026-12-27-avisos-erp-y-huella/evidencia/02-salida-de-plata.txt`).
- Aceptado: frenado y libre, con su versión y el token de servicio.
- Límite: sin credencial de servicio no se pregunta y no se sabe.
- Inválido: 404, 403, 500, otro negocio, un campo que falta o una demora no son una respuesta.

## H2 — Idempotencia: huella sellada en erp y prueba de cumplimiento
**CA:** Dado un pedido con clave a erp, cuando se guarda, entonces su huella va sellada; y las mutaciones de cumplimiento cumplen el contrato de la clave.
**DoD:** suites de `comun-web`, `erp` y `cumplimiento` y los `verificar_*.py` en verde. **Estado:** EN CURSO

### H2.S1 — Cambio y pruebas
**CA:** el de H2. **DoD:** el de H2. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Huella con llave, activada en erp | lo guardado no es el resumen a secas | pruebas `Idempotencia` y `HuellaDeLaPeticion` | HECHO |
| H2.S1.M2 | `IdempotenciaPersistidaTest` en cumplimiento | todas sus mutaciones pasan | `integrationTest --tests` | HECHO |
| H2.S1.M3 | Regresión de los módulos tocados | sin fallas | suites completas y verificadores | EN CURSO |

Contrato simulado de H2.S1.M3 (regla 65): no depende de un tercero; espera la corrida local en curso.
