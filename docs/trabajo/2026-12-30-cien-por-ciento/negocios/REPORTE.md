> **AVANCE: 4 / 5 — 80 %.** Por filas de los planes: 18 de 20 cerradas; las 2 que faltan son la misma pieza (causa común del cribado).

# Reporte — Lote `negocios`

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-negocios-20261230`
- Peldaño: `VERIFIED` para el freno y el permiso de devolución (servicios reales en una pila desechable); `TESTED` para el resto. No es `REGRESSION_VERIFIED`: no corrió la CI completa y nadie revisó el trabajo.

## Completado
| Plan | Filas | Cómo se probó |
|---|---|---|
| `e1-negocio-frenado` | M1 a M7 (ya estaban en `dev`) | `nucleo-financiero` y `auditoria` completas |
| `e1-retiros-de-negocio-despachados` | M5 a M10 (ya estaban en `dev`) | las mismas |
| `freno-de-un-negocio` | H1.S2.M5 | recorrido con servicios reales: 27 PASS, 0 FAIL |
| `cierre-vinculos` | H1.S2.M3, H2.S1.M1, H2.S1.M2 | suites, specs, capturas y el mismo recorrido |
| `e7-vinculos-con-un-negocio` | M6 | suites, specs y capturas |

Lo nuevo:
- **Una sola devolución de un negocio frenado**: la pide una persona de Cumplimiento y la aprueba otra; se usa una vez. Pantalla «Devoluciones en revisión».
- **Declaración de no tener relación**: vale un año o hasta que cambie el representante. El diálogo de firma dice cómo seguir.

Las dos nacen apagadas: `SOCIOS_DEVOLUCION_UNICA_HABILITADA` y `SOCIOS_DECLARACION_SIN_VINCULO_EXIGIDA` en `false`.

## A medias
### H1.S1.M5 — Causa común del cribado
- Qué anda: la medida de CU-134 y el cribado frenan las salidas con el mismo código y mensaje.
- Qué no anda: la diligencia vencida (condición 107) no frena: `identidad` no la emite.
- Qué falta: definir qué pasa al vencer la diligencia, emitirlo desde `identidad` y repetir la prueba con las tres causas (la de R4).
- Dónde quedó: sin código a medias; todo compila y pasa.

## Pendiente
ninguna.

## Qué cambia al desplegar, aun con todo apagado
1. **Un reverso (CU-14) que sacaría plata de un negocio frenado ahora espera** (422 AP-CU14-15). Antes se ejecutaba. La devolución por reclamo, que libera dinero retenido del comprador, no cambia.
2. Autorizar un reverso que saca plata de un negocio pregunta el freno: si `publicidad` no contesta, 503 AP-CU14-18 y no se mueve nada.

Orden: `sql/aplicar.sql` (tablas `liberacion_de_devolucion` y `declaracion_sin_vinculo`, R-BIL-65 y R-PUB-54; solo agrega) → `publicidad` (5.15.0) → `nucleo-financiero` (4.9.0) → backoffice. Volver atrás: los servicios a la versión anterior; lo agregado en la base puede quedar.

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | El permiso no asienta. La devolución es el reverso de CU-14 con su contra-asiento; en el recorrido `SUM(debe) = SUM(haber)` |
| Idempotencia | Un permiso por solicitud (índice único) y de un solo uso; dos consumos a la vez gastan uno |
| Cuadre | Recorrido: el saldo del negocio bajó exactamente los 300,00 de esa venta |
| Reversa | No cambia: CU-14 |
| Redondeo | No hay divisiones |

## Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Que una sola persona saque plata de un negocio frenado | Dos personas, también en la base (R-BIL-65), ninguna parte del negocio | `CU14PermisoDeDevolucionTest`, recorrido (AP-CU14-17) |
| Que otro cargo pida o apruebe | `CUMPLIMIENTO_CASOS_DECIDIR` | `PermisoDeDevolucionWebTest` |
| Que alguien declare por otra persona | El declarante sale del token; un campo de más es 400 | `DeclaracionSinVinculoWebTest` |
| Riesgo residual | La declaración es la palabra de quien firma | — |

## Evidencia
- `docs/trabajo/2026-12-27-freno-de-un-negocio/evidencia/03-salida-con-freno-real.txt`
- `docs/trabajo/2026-12-27-cierre-vinculos/evidencia/cierre-2026-12-30.txt`
- `evidencia/cierre-2026-12-30.txt` de los dos planes `e1-…`; `e18…/evidencia/H3.S2.M15-2026-12-30.txt`
- Corridas completas sin fallas: `nucleo-financiero` 2232, `publicidad` 1262, `cumplimiento` 1005, `kyc` 276, `auditoria` 418; backoffice 2902 y accesibilidad 142; `testBarrido` y `scripts/verificar_*.py`.
- Capturas (locales, no versionadas), de `e2e/visual-firmas-de-un-negocio.e2e.ts`, contra un doble.

## No cubierto
- TEST, producción y datos reales. Cross-browser (solo Chromium). La CI completa.
- En el recorrido las banderas y los criterios de cribado fueron sintéticos, en un override local. También se encendió el reverso de pago con QR (apagado por la condición 132) para tener una venta que devolver.
- La declaración en la firma de retiros se probó con pruebas y pantalla contra un doble; con servicios reales se ejercitó al firmar el permiso de devolución.

## Desvíos del plan
- El permiso de una sola devolución vive en `nucleo-financiero` y no en `cumplimiento`, como proponía la novena tanda: ahí están la billetera y el freno, y se gasta en la misma transacción.
- El recorrido encontró que la regla de la declaración alcanzaba también a quien resuelve una coincidencia; se corrigió para que solo la pida quien firma plata, con su prueba.

## Riesgos residuales
- **Antes de encender:** que los dos firmantes sigan sin parte se comprueba antes de abrir la transacción que gasta el permiso (se pregunta a `publicidad`, y no se llama a otro servicio con la transacción abierta). Queda una ventana de esa duración en la que alguien podría pasar a tener parte.
- **Antes de encender:** el permiso de una sola devolución no vence ni se revoca; una vez aprobado queda disponible hasta usarse. Al gastarlo se vuelve a comprobar que quienes firmaron sigan sin parte.
- Con la configuración de hoy, una venta a un negocio casi no tiene reverso a mano (compra entregada y pago con QR están cerrados): el permiso sirve cuando alguno de esos caminos se habilite o llegue el reverso por reclamo.
- Al encender la declaración, quien firma sin documento comparable no puede firmar hasta declarar.
- En móvil, la tabla de datos del diálogo de firma de retiros queda muy angosta (ya era así).
- La cuota con saldo la frena el cribado y no la medida de identidad, así que por ahí las causas se distinguen (es la decisión D14).

## Preguntas
| Pregunta | Recomendación | Quién |
|---|---|---|
| ¿Confirman el permiso de una sola devolución y la declaración (regla y texto)? | Confirmar antes de encender cualquiera de las dos | Cumplimiento |
| ¿Está bien que un reverso de un negocio frenado espere, aun con el permiso apagado? | Sí: es la condición 84 | Dueño y Cumplimiento |
| ¿Qué pasa cuando vence la diligencia de una persona (condición 107)? | Que `identidad` frene las salidas igual que una medida, con aviso previo y plazo | Cumplimiento |
| ¿La cuota con saldo debe distinguirse entre causas? | Dejar D14 como está | Cumplimiento |
