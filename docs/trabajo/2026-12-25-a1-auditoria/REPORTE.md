# Reporte — A1: auditoría del pedido original y pasada final

> **AVANCE: 6 / 6 — 100 % de las microtareas de A1.** Auditoría y matriz entregadas; las celdas de mayor daño sin prueba, ejecutadas contra `dev` con servicios reales. **La pasada completa sobre `dev` NO está terminada: A1 cubrió dinero, acceso y grupo; faltan marketplace, proveedores, publicidad, links, soporte y avisos, repartidos a P2 y P3.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/a1-auditoria-20261225`
- Peldaño de evidencia: la auditoría es `DISCOVERED` (lectura de código); las celdas que A1 ejecutó son `VERIFIED` por observación en runtime contra `dev` d3d7f9ca5 con 17 servicios, PostgreSQL, Kafka, Kong y NGINX reales (almacén y buzón de correo, dobles; datos sintéticos).

## Completado
| ID | Qué se logró | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Huecos sin dueño avisados a la orquestadora | `send_message` | PASS: dos mensajes entregados |
| H1.S1.M2 | `AUDITORIA.md`: cada frase del pedido y las 70 brechas con veredicto y evidencia | `evidencia/ids-inventario.txt` | PASS: 70 IDs, 0 faltantes |
| H2.S1.M1 | `MATRIZ.md`: 39 flujos × 3 escenarios | `evidencia/matriz-completa.txt` | PASS: 117 celdas, 0 vacías |
| H2.S1.M2 | Reparto en tres sesiones sin pisarse | mismo archivo | PASS: 39 flujos, 0 repetidos |
| H3.S1.M1 | 17 servicios de `dev` arriba y sanos | readiness de cada uno | PASS |
| H3.S1.M2 | Celdas de mayor daño de dinero, acceso y grupo ejecutadas | `evidencia/celdas-dev.md` | PASS con hallazgos; cuadre final 0 descuadrados, 0 personas negativas |

## A medias
### H3.S1.M2 — Pasada final sobre `dev` completo
- **Qué anda:** A1 ejecutó dinero (recarga, transferencia, concurrencia, un servicio caído a mitad, cada dependencia en pausa), acceso (alta, ingreso, sesión, segundo factor) y el ciclo de grupo entero (alta → cuota → sorteo → entrega → reversa → 2.º período). El mayor cuadra en todo: 300,00 = contrato = pozo; 0 asientos descuadrados; 0 billeteras de personas en negativo. El detalle por celda está en `evidencia/celdas-dev.md`.
- **Qué no anda / qué falta exactamente:** las celdas de marketplace, proveedores (KYP), publicidad, links (P2) y soporte, avisos, autenticador, operación (P3) no las ejecutó A1 — van a las sesiones probadoras P2 y P3, que no deben probar lo que escribieron. La `MATRIZ.md` las deja listas.
- **Dónde quedó:** la rama `claude/a1-auditoria-20261225`, con documentos. Los guiones y las salidas con pasos NO están en el repositorio (decisión de la orquestadora por tratarse de un repo público): viven fuera y se pasaron por mensaje a las dueñas.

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
| A confirmar | Respuesta de `pago-con-saldo` con saldo insuficiente | aportes / E1 |
| P3 | Error genérico ante importe cero o dato inválido | E1 |

Ninguno de estos hallazgos implicó pérdida de dinero, descuadre del mayor ni billetera de persona en negativo: el cuadre final quedó en 0 y 0.

## Evidencia
```text
AUDITORIA.md        70 IDs del inventario, 0 faltantes
MATRIZ.md           117 celdas, 0 vacías; 39 flujos, 0 repetidos
celdas-dev.md       resultado por celda (sin pasos), cuadre final 0 | 0
```
- Capturas: ninguna; A1 no cambió pantallas.
- Guiones y salidas con pasos: fuera del repositorio, por mensaje a las dueñas.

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
