# Decisiones de Pablo — segunda ronda (2026-12-09)

Tomadas por Pablo el 2026-12-09 por cuestionario (todas la opción recomendada). Cierran los
`DECISION_REQUIRED` que quedaban en los planes de `dev`. Continúan D1–D20
(`docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md`).

| # | Tema | Decisión | Destraba |
|---|---|---|---|
| D21 | Comisión en el mayor | D CXC comisiones `1.2.01` / H ingreso `4.1` / H impuesto por pagar `2.2.01` (una línea). El evento `tarifas.comision_devengada` lleva el código de cuenta (regla 98.1: tarifas no lee el plan de cuentas). Ajustes del contador, por contra-asiento. | mayor-otras-operaciones H1.S2.M1 |
| D22 | Reembolso | Vuelve a la **billetera** del participante (`SALDO_USUARIOS`); la salida al banco es el retiro con step-up (D5). | mayor-otras-operaciones H1.S2.M2 |
| D23 | Deducciones de la entrega | Solo la **deuda propia** del beneficiario cubierta por el fondo de garantía; vuelve al fondo; nunca supera la bolsa; una línea por deducción. | mayor-otras-operaciones H1.S2.M3 |
| D24 | Fondo de garantía | Sus movimientos van **al mayor** (aporte al fondo, cobertura, recuperación). | mayor-otras-operaciones H1.S2.M4 |
| D25 | Organizador | Se elimina el organizador profesional (postulación, habilitación, contrato, evaluación, CU-90). **El creador del grupo, con KYC aprobado, lo administra** sin custodia (regla 91.5). | plan-correcciones H2.S1.M6 |
| D26 | Identidad caída en traspaso | **503** reintentable («no pudimos verificar tu identidad ahora»), sigue fallando cerrado. | tanda2-l3l5 H1.S1.M4 |
| D27 | Tablas de subastas | Autorizado DROP de `subasta_cupo`, `puja_subasta`, `oferta_turno`, `cesion_derecho` con backup restaurado y probado, conteo previo, retirando antes la lectura de `entregas`; el mecanismo `CONTRAER_*` aborta si hay filas. | tanda2-l2 H1.S1.M2 |
| D28 | `cobrarAporte` | Se **retira ya**: 410 con mensaje de actualizar la app. | tanda2-l1 H1.S1.M3, impl4-tanda2 H2.S1.M2 |
| D29 | Cotización BCB | **Descarga diaria automática** de la cotización oficial del BCB con URL, fecha y hora; cotización vencida → la conversión se rechaza. | tanda2-l3l5 H1.S2.M8 |
| D30 | «Listo para producción» | **Beta cerrada con pagos simulados**: producción desplegada y endurecida, usuarios invitados, interruptor de servidor que impide dinero real. Jurídico/proveedores/capital son la única condición para encenderlo. | endurecimiento-integral H15/H16 (parcial) |
| D31 | Tamaño del piloto | **10 grupos y 100 personas**, rechazado en el servidor al excederlo. | endurecimiento-integral H16.S1.M1 |
| D32 | Parámetros financieros | **Provisionales firmados por Pablo** (fuente: Pablo, fecha), marcados provisionales del piloto hasta confirmación de Cumplimiento. | plan-correcciones H3.S8.M6 |

Siguen siendo de Pablo, fuera del código: asesor jurídico, proveedores, capital, responsable
fiscal, opinión de Cumplimiento, pruebas en el iPhone.
