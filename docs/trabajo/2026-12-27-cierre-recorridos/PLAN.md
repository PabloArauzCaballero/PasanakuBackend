# Plan — Cierre de recorridos con todos los servicios juntos

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: `dev` 84c61c883 y el arnés de `2026-12-25-d1-pases/ensayo` · **PRODUCCIÓN: no se toca**
- Resultado observable: quien lee los planes de origen ve cada fila cerrada con su salida real, o abierta con lo que le falta.
- Kill-test: una fila marcada HECHO sin una salida en `evidencia/` de este trabajo o del de origen.

## Alcance
- IN: las 12 filas de recorridos y las 12 filas viejas pedidas; arreglos chicos con su prueba si algo falla.
- OUT: PR, `dev`, `test`, `main`, ramas ajenas, servidor real, direcciones de TEST, arreglos grandes.
- El levantado compila una sola versión (`dev`), no dos: acá no se ensaya el pase.
- Fuera de lo público: el detalle de fallas abiertas va a la sesión que coordina, no a este documento.
- Ambigüedades registradas: ninguna.

## H1 — Recorridos con los servicios juntos
**CA:** Dado `dev` levantado entero en contenedores, cuando una cuenta sintética hace el recorrido por el gateway, entonces ocurre lo que pide la fila de origen y el mayor cuadra.
**DoD:** salida literal en `evidencia/` y la fila de origen actualizada.
**Estado:** A MEDIAS

### H1.S1 — Levantar
**CA:** los 17 servicios y el gateway sanos. **DoD:** `docker ps` con 18 sanos y `ejercicio.py` sin operaciones mal. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Compilar `dev` y armar las imágenes | 17 jar y 19 imágenes | `docker images 'aportaya/*:nuevo'` → 19 | HECHO |
| H1.S1.M2 | Levantar todo junto | 18 sanos y el ejercicio sin fallas | `stack.sh … infra viejo pase` → `operaciones mal: 0` | HECHO |

### H1.S2 — Recorridos (cada fila cierra una de origen)
**CA:** el de la fila de origen. **DoD:** la salida nombrada. **Estado:** A MEDIAS

| ID | Microtarea (fila de origen) | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Retirar (a1 H4.S2.M1) | feliz, peor y límite con veredicto | guion de retiro → 0 MAL | HECHO |
| H1.S2.M2 | Pagar a un negocio (a1 H4.S2.M2) | feliz, peor y límite con veredicto | guion de compra → 0 MAL | HECHO |
| H1.S2.M3 | Umbral de reporte por HTTP (a1 H4.S3.M2) | la operación que cruza se completa y queda registrada | guion de umbral → 0 MAL | HECHO |
| H1.S2.M4 | Ciclo de grupo iniciado con QR externo (a1 H4.S3.M11) | registro al sumar y pozo entero | guion de grupo → 0 MAL | A MEDIAS — **2026-12-30:** la emisión ya existe en `aportes` (apagada, `CUOTA_POR_QR_HABILITADO=false`) y el grupo llegó a FINALIZADO con las cuotas de los periodos 1 y 3 por QR externo y el pozo entero (`../2026-12-30-cien-por-ciento/qr-cuota/evidencia/grupo-cuota-qr.txt`). No se cumple «registro al sumar» cuando la cuota va por QR: decisión de Cumplimiento pendiente |
| H1.S2.M5 | Devolución del fondo (a1 H4.S4.M6) | con el interruptor apagado nada, encendido una vez | guion de fondo → 0 MAL | HECHO |
| H1.S2.M6 | Comisión devuelta (a1 H4.S4.M7) | un asiento por devolución, a cuenta de movimiento | guion de comisión → 0 MAL | HECHO |
| H1.S2.M7 | Sello de un grupo de más de un año (t2 H3.S3.M7) | se sella y la cola muerta queda vacía | guion de sello → 0 MAL | HECHO |
| H1.S2.M8 | App contra el stack (t2 H3.S3.M8) | ingresa y paga | navegador contra el gateway | HECHO |
| H1.S2.M9 | Fotos y audios del chat (t2 H3.S5.M5) | las dos partes sí, nadie más | recorrido `adj` → todo OK | HECHO |
| H1.S2.M10 | Matriz de lo mostrado (t2 H3.S5.M10) | ninguna fila de dinero o identidad en «sin probar» | `grep` sobre la matriz → 0 | A MEDIAS — 2027-01-01, espejo de t2 H3.S5.M10. **Anda:** pagar por QR visto en un EMULADOR Android en la nube; cinco casillas más pasan a SIMULADO con su prueba. **No anda:** `grep -c -i "sin probar"` sobre la matriz → 22 líneas, no 0. **Falta:** mostrar contra servicios las casillas que quedan (detalle en la fila de t2). **Dónde quedó:** `../2026-12-25-t2-integracion/MATRIZ-DE-LO-MOSTRADO.md`, rama `claude/f1-emulador-nube-20261231`. · **2027-01-01, segunda tanda:** más casillas vistas en EMULADOR (matriz versión 13: invitación por cámara, grupo completo, tienda y ficha con servicio apagado, recarga) y las que versiones 9 a 11 ya habían visto por pantalla remiten a ellas. `grep -c -i "sin probar"` → 11 líneas, con motivo cada casilla; **sigue A MEDIAS** (backoffice, traspaso con grupo en curso, aviso y alarma, recarga en revisión sin pantalla). · **2027-01-02:** guiones contra la pila de Actions (56 de 56, corrida 53288598982; matriz versión 14). Quedan cinco motivos «sin probar» (recarga en revisión en pantalla, correo o teléfono y alarma, acuerdo por Kafka, reverso de cuota por QR, Grafana); el criterio pide ninguno: sigue A MEDIAS ([reporte](../2027-01-02-matriz-pila/REPORTE.md)). · **2027-01-02 (v15):** la recarga en revisión ya se vio por pantalla en el emulador (corrida 53304381364). Quedan cuatro motivos; sigue A MEDIAS. |
| H1.S2.M11 | La respuesta llega a soporte (e4-app-marketplace H7.S1.M2) | 0 diferencias de contrato y llega | guion de reclamo → 0 MAL | HECHO CONTRA UN DOBLE (regla 65: correcto, límite e inválido, 14 pruebas; la comparación con el contrato publicado y el recorrido real siguen pendientes y la fila de origen abierta) |
| H1.S2.M12 | Cuenta suspendida (e4-cuenta-suspendida H1.S3.M3) | suspender, responder, pagar y volver | guion de suspensión → 0 MAL | HECHO — primero contra un doble (16 pruebas); el 2026-12-30 con E17 y E1 reales: `../2026-12-25-e4-cuenta-suspendida/evidencia/H1.S3.M3-suspension-real.txt` |
| H1.S2.M13 | Reclamo con la cuenta real (e4-reclamo-que-frena H1.S2.M2) | sin persona inventada | `h14.py` y su recorrido | HECHO |
| H1.S2.M14 | Soporte, publicidad y núcleo (e5-soporte H7.S2.M5) | el caso completo, con el dinero | guion de reclamo → mayor cuadrado | HECHO CONTRA UN DOBLE (regla 65: correcto, límite e inválido, 11 pruebas; E3 y E11 reales y el dinero pendientes, fila de origen abierta) |

## H2 — Filas viejas, por contenido y evidencia
**CA:** Dada una fila vieja, cuando se compara su criterio con `dev`, entonces queda HECHO o DESCARTADO con su prueba, o abierta con lo que falta.
**DoD:** comando y salida por fila en `evidencia/filas-viejas.txt`.
**Estado:** HECHO

### H2.S1 — Revisión
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | t2-integracion H1.S2.M4 a M7 | reemplazada por `dev` con las mismas pruebas en verde, o no | trabajos de la corrida de `dev` | HECHO |
| H2.S1.M2 | tanda-tres H1.S1.M4 y M5 | CI y ascendencia comprobadas | `gh api` y `merge-base` | HECHO |
| H2.S1.M3 | e11-bandeja-de-retiros H1.S2.M3, H1.S3.M1 y M2 | la bandeja de #1129 cumple cada criterio, o no | archivos y pruebas de `dev` | HECHO |
| H2.S1.M4 | e1-union-pagar-por-un-banco H1.S1.M3 y M4 | regresión y vistos comprobados | corrida y revisiones de los PR | HECHO |
| H2.S1.M5 | e5-corrida-chica H1.S1.M9 y M11 | comprobadas | plan y corridas de E2E | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Memoria: 17 servicios en 15 GB | caídas falsas | topes del arnés; el navegador y Flutter, de a uno |
| Corte a las 00:30 UTC | filas sin correr | primero dinero, después lo visual; se sube cada avance |
