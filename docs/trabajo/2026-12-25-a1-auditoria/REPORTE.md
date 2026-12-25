# Reporte — A1: auditoría del pedido original y pasada final

> **AVANCE: 10 / 14 — 71,4 % de las microtareas de A1.** Auditoría y matriz entregadas; celdas de mayor daño ejecutadas contra `dev`; **vuelta adelantada P1 dinero** sobre `dev 6bbe43ddd` + pila aprobada. **No es la pasada final.** De mi lote P1 (retirar, pagar a negocio, pagar cuota, umbral): cuota y umbral verificados; retiro parcial (cotización + controles; el feliz depende del step-up que cubre T2); pagar a negocio sin ejecutar (no hay catálogo de tienda sembrado).

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/a1-auditoria-20261225`
- Peldaño de evidencia: la auditoría es `DISCOVERED` (lectura de código); las celdas ejecutadas son `VERIFIED` por observación en runtime. Primera tanda contra `dev d3d7f9ca5`; vuelta P1 dinero contra el banco `dev 6bbe43ddd` + pila (#993/#1053/#1007), worktree `wip/a1-banco-p1-20261225`, 17 servicios + Kong + NGINX reales (almacén S3 y correo, dobles; datos sintéticos).

## Completado
| ID | Qué se logró | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Huecos sin dueño avisados a la orquestadora | `send_message` | PASS: dos mensajes entregados |
| H1.S1.M2 | `AUDITORIA.md`: cada frase del pedido y las 70 brechas con veredicto y evidencia | `evidencia/ids-inventario.txt` | PASS: 70 IDs, 0 faltantes |
| H2.S1.M1 | `MATRIZ.md`: 39 flujos × 3 escenarios | `evidencia/matriz-completa.txt` | PASS: 117 celdas, 0 vacías |
| H2.S1.M2 | Reparto en tres sesiones sin pisarse | mismo archivo | PASS: 39 flujos, 0 repetidos |
| H3.S1.M1 | 17 servicios de `dev` arriba y sanos | readiness de cada uno | PASS |
| H3.S1.M2 | Celdas de mayor daño de dinero, acceso y grupo ejecutadas | `evidencia/celdas-dev.md` | PASS con hallazgos; cuadre final 0 descuadrados, 0 personas negativas |
| H4.S1 | Banco dev 6bbe43ddd + pila armado y stack UP | `git log` worktree + salud | PASS: merge limpio de 2bbc3f7f8; 22/23 healthy |
| H4.S2.M3 | Pagar cuota — comportamiento correcto | `evidencia/p1-dinero/cuota.log` + SQL | PASS: idempotencia 1 cobro; centavo→422; inválidos 400/410/422; cuadre 0/0 |
| H4.S3.M1 | Umbral acumulado por HTTP (recarga/transferencia) | `pruebas_umbral.py` (fuera del repo) | PASS: rechazo limpio sin plata a medias; detalle a orquestadora+E18 |

## A medias
### H3.S1.M2 — Pasada final sobre `dev` completo
- **Qué anda:** A1 ejecutó dinero (recarga, transferencia, concurrencia, un servicio caído a mitad, cada dependencia en pausa), acceso (alta, ingreso, sesión, segundo factor) y el ciclo de grupo entero (alta → cuota → sorteo → entrega → reversa → 2.º período). El mayor cuadra en todo: 300,00 = contrato = pozo; 0 asientos descuadrados; 0 billeteras de personas en negativo. El detalle por celda está en `evidencia/celdas-dev.md`.
- **Qué no anda / qué falta exactamente:** las celdas de marketplace, proveedores (KYP), publicidad, links (P2) y soporte, avisos, autenticador, operación (P3) no las ejecutó A1 — van a las sesiones probadoras P2 y P3, que no deben probar lo que escribieron. La `MATRIZ.md` las deja listas.
- **Dónde quedó:** la rama `claude/a1-auditoria-20261225`, con documentos. Los guiones y las salidas con pasos NO están en el repositorio (decisión de la orquestadora por tratarse de un repo público): viven fuera y se pasaron por mensaje a las dueñas.

### H4.S2.M1 — Retirar (vuelta P1)
- **Qué anda:** la cotización de retiro responde y los controles negativos frenan: sin cuenta de cobro registrada → `422 AP-CU11-04`, saldo intacto; cuadre del mayor 0/0. La cotización de 100,00 devuelve `comision=0,00 · gratuita=true`.
- **Qué no anda:** el retiro no cobra comisión (sale gratuita) — hallazgo de dinero, coincide con la pista de T2 (la rama no alinea el concepto de tarifa del retiro). No es descuadre; es comisión no cobrada.
- **Qué falta exactamente:** el camino feliz y la idempotencia en vuelo (incl. repetir con orden `EN_PROCESO`) exigen la evidencia step-up (JWT de `identidad`, un solo uso, ligado a cuenta+destino+monto); los cubre T2 con `CU11…Test`. Faltan además los casos cuenta-sin-verificar y cuenta-ajena (la fuente del documento del usuario está en el expediente KYC, no en `identidad.usuario`).
- **Dónde quedó:** `evidencia/p1-dinero/retiro.log` y `resumen.md`; guion `pruebas_retiro.py` fuera del repo. El hallazgo de comisión 0 se avisa a tarifas/E1 y a la orquestadora.

### H4.S2.M2 — Pagar a negocio (vuelta P1)
- **Qué anda:** nada ejecutado todavía; el contrato está localizado.
- **Qué no anda / falta:** `POST /publicidad/compras` exige `publicacionId` de una oferta de tienda y **no hay ninguna sembrada** (0); el stack no trae un aliado con catálogo. Hay que armar el lado del aliado (negocio + publicación) para comprar.
- **Qué falta exactamente:** crear/sembrar un aliado con una publicación, luego comprar (`RETENIDA`), confirmar entrega (`PAGADA`) y liberar; el tope aplicable es el del concepto `TRANSFERENCIA`.
- **Dónde quedó:** sin código propio; contrato nombrado en `evidencia/p1-dinero/resumen.md`. Coordinado con T2, que tiene `CU139CompraRolRealTest`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Ejecución de P2 y P3 | TODO | Las sesiones probadoras que la orquestadora asigne |
| Segunda vuelta tras corregir los hallazgos | TODO | Que las dueñas corrijan (E17, E6+E15, E10+E6, E1, aportes) |

## Hallazgos
El detalle de cada uno (qué se observó, con qué datos y qué control falta) se pasó por `send_message` a la orquestadora y de ahí a cada dueña; no se escribe acá por ser un repositorio público. Resumen por prioridad y dueña:

| Prio | Área | Dueña asignada |
|---|---|---|
| P0 | Recuperación de acceso de una persona | E17 + E2 |
| P1 | Validación de los datos del alta en el servidor | E17 |
| P1 | Freno por intentos fallidos de ingreso | E17 |
| P1 | Alarma de operación sin asiento (leído) | E6 + E15 |
| P2 | Disponibilidad tras reiniciar un servicio | E10 + E6 |
| P2 | Mensaje cuando no se puede comprobar el destino de una transferencia | E1 |
| P2 | Transferencia a la propia cuenta | E1 |
| P1 | Comisión del retiro sale 0,00 (concepto de tarifa desalineado en la rama) | tarifas / E1 |
| P2 | Tope de saldo por nivel de debida diligencia no se aplica en la recarga | núcleo-financiero + cumplimiento |
| ~~A confirmar~~ RETRACTADO | `pago-con-saldo` con saldo insuficiente: **se comporta bien** (422 AP-CU21-03, cuota PENDIENTE). Mi hallazgo previo del centavo era falso | — |
| P3 | Error genérico ante importe cero o dato inválido | E1 |

Ninguno de estos hallazgos implicó pérdida de dinero, descuadre del mayor ni billetera de persona en negativo: el cuadre final quedó en 0 y 0.

## Evidencia
```text
AUDITORIA.md              70 IDs del inventario, 0 faltantes
MATRIZ.md                 117 celdas, 0 vacías; 39 flujos, 0 repetidos
celdas-dev.md             resultado por celda (sin pasos), cuadre final 0 | 0
p1-dinero/cuota.log       pago de cuota: idempotencia, centavo 422, inválidos; cuadre 0/0
p1-dinero/retiro.log      cotización (comisión 0) + controles negativos; saldo intacto
p1-dinero/resumen.md      resumen por operación + no cubierto
```
- Capturas: ninguna; A1 no cambió pantallas.
- Guiones (`pruebas_cuota.py`, `pruebas_umbral.py`, `pruebas_retiro.py`) y el detalle del umbral: fuera del repositorio; el umbral se pasó por mensaje a la orquestadora y a E18.

## No cubierto
- Marketplace, KYP, publicidad, links, soporte, avisos, autenticador y operación: repartidos a P2 y P3.
- Un teléfono real, la cámara, el servidor de TEST y el correo real: todo fue por HTTP contra el stack local.
- El contenido de las pruebas automáticas citadas en la matriz: verificadas por nombre de archivo, no auditadas por dentro.

## Desvíos del plan
- Se movieron cuota, entrega, mora y garantía al lote de Dinero porque comparten el mayor.
- A pedido de la orquestadora, los guiones y sus salidas se sacaron de la rama tras un primer push; siguen en el historial de git, que no se reescribe por decisión de la casa.

## Riesgos residuales
- Un commit anterior de esta rama conserva los guiones y las salidas con pasos. Si importa que no queden en un repositorio público, hay que reescribir el historial de la rama, y eso lo decide quien corresponda.

## Decisiones y ambigüedades
- «Necesito un grafana y…»: la frase del pedido quedó cortada. A confirmar con el usuario qué seguía.
- «PIN, huella o código»: solo hay código (autenticador y correo). A confirmar si alcanza o si falta PIN/huella.
- Supuesto: la cuenta de retiro es la misma que la de cobro (confirmado por el usuario según `REGLAS-SESIONES.md`).
