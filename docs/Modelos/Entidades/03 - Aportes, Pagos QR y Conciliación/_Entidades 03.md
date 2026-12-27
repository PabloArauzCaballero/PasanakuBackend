---
tags:
  - moc
  - modulo/03-aportes-pagos-qr-y-conciliacion
modulo: "03 — Aportes, Pagos QR y Conciliación"
entidades: 32
---

# 03 — Aportes, Pagos QR y Conciliación · entidades

Las **32 tablas** de este módulo. Justificación de negocio en [[03_aportes_pagos_qr]].

[[_Entidades|← Todas las entidades]] · [[Index]]

| Tabla | Columnas | FK sal. | FK ent. |
| --- | --: | --: | --: |
| [[politica_mora]] | 10 | 1 | 2 |
| [[obligacion_aporte]] | 23 | 7 | 8 |
| [[preferencia_pago_automatico]] | 5 | 1 | 0 |
| [[corrida_pago_automatico]] | 9 | 1 | 0 |
| [[plan_regularizacion]] | 7 | 2 | 2 |
| [[proveedor_pago]] | 13 | 0 | 9 |
| [[orden_cobro]] | 14 | 2 | 5 |
| [[qr_cobro]] | 9 | 1 | 0 |
| [[enlace_pago_rapido]] | 6 | 2 | 0 |
| [[intento_pago]] | 10 | 1 | 1 |
| [[pago]] | 18 | 4 | 10 |
| [[constancia_pago]] | 7 | 1 | 0 |
| [[reembolso]] | 12 | 3 | 1 |
| [[historial_estado_pago]] | 6 | 1 | 0 |
| [[historial_estado_webhook]] | 7 | 1 | 0 |
| [[historial_estado_reembolso]] | 7 | 2 | 0 |
| [[disputa_pago]] | 11 | 1 | 0 |
| [[extracto_bancario]] | 11 | 2 | 1 |
| [[movimiento_bancario]] | 9 | 1 | 2 |
| [[conciliacion]] | 9 | 3 | 1 |
| [[excepcion_conciliacion]] | 11 | 2 | 0 |
| [[pago_sin_aplicar]] | 14 | 4 | 1 |
| [[resolucion_pago_sin_aplicar]] | 11 | 1 | 0 |
| [[webhook_pasarela]] | 13 | 2 | 0 |
| [[webhook_clave]] | 4 | 0 | 0 |
| [[tipo_cambio]] | 8 | 0 | 0 |
| [[cuenta_contable]] | 12 | 3 | 13 |
| [[asiento_contable]] | 11 | 4 | 14 |
| [[movimiento_contable]] | 7 | 2 | 0 |
| [[hecho_contable_recibido]] | 15 | 0 | 0 |
| [[control_saldo_contable]] | 5 | 0 | 0 |
| [[cierre_diario]] | 11 | 1 | 1 |
