---
tags:
  - moc
  - modulo/10-billetera-custodia-y-dinero-electronico
modulo: "10 — Billetera, Custodia y Dinero Electrónico"
entidades: 33
---

# 10 — Billetera, Custodia y Dinero Electrónico · entidades

Las **33 tablas** de este módulo. Justificación de negocio en [[10_billetera_custodia]].

[[_Entidades|← Todas las entidades]] · [[Index]]

| Tabla | Columnas | FK sal. | FK ent. |
| --- | --: | --: | --: |
| [[politica_billetera]] | 11 | 1 | 1 |
| [[cuenta_billetera]] | 19 | 4 | 16 |
| [[saldo_diario_billetera]] | 9 | 1 | 0 |
| [[transaccion_billetera]] | 22 | 5 | 20 |
| [[movimiento_billetera]] | 10 | 2 | 0 |
| [[retencion_saldo]] | 14 | 3 | 2 |
| [[reverso_transaccion]] | 10 | 3 | 1 |
| [[solicitud_reverso]] | 13 | 5 | 0 |
| [[instrumento_fondeo]] | 17 | 1 | 2 |
| [[evidencia_mfa_consumida]] | 5 | 1 | 0 |
| [[orden_recarga]] | 21 | 5 | 1 |
| [[orden_retiro]] | 21 | 7 | 1 |
| [[reparto_del_cierre]] | 14 | 1 | 0 |
| [[cierre_de_grupo]] | 8 | 0 | 0 |
| [[devolucion_de_movimiento]] | 8 | 2 | 0 |
| [[transferencia_p2p]] | 11 | 5 | 0 |
| [[cuenta_custodia]] | 14 | 0 | 2 |
| [[movimiento_custodia]] | 11 | 2 | 0 |
| [[conciliacion_custodia]] | 13 | 3 | 1 |
| [[descuadre_custodia]] | 12 | 3 | 0 |
| [[limite_operativo_billetera]] | 11 | 0 | 1 |
| [[consumo_limite]] | 8 | 2 | 0 |
| [[respuesta_idempotente]] | 9 | 1 | 0 |
| [[regla_antifraude]] | 10 | 1 | 0 |
| [[evaluacion_antifraude]] | 11 | 3 | 0 |
| [[bloqueo_saldo]] | 16 | 4 | 1 |
| [[estado_cuenta_billetera]] | 18 | 2 | 0 |
| [[certificado_saldo]] | 10 | 2 | 0 |
| [[solicitud_cierre_billetera]] | 10 | 3 | 0 |
| [[discrepancia_proveedor]] | 11 | 0 | 0 |
| [[recarga_sin_acreditar]] | 13 | 4 | 1 |
| [[resolucion_recarga_sin_acreditar]] | 11 | 1 | 0 |
| [[qr_transferencia]] | 11 | 2 | 0 |
