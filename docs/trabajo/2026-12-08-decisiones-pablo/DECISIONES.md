# Decisiones de Pablo — 2026-12-08

Tomadas por Pablo el 2026-12-08 en la sesión del orquestador, eligiendo entre opciones con su motivo.
Cada una destraba filas `DECISION_REQUIRED`; quien implemente cita este archivo.

| # | Tema | Decisión | Filas que destraba |
|---|---|---|---|
| D1 | Alias de un compañero | Política RLS por grupo compartido (no rol de sistema) | campania-cu-principales H6.S4.M1, H3.S6.M1 |
| D2 | Billetera ajena en el backoffice | Exige `BILLETERA_VER_TERCEROS` | campania-cu-principales H5.S5.M1 |
| D3 | Revocar un permiso | Fecha de fin (vigencia), nunca `DELETE` | ejec2-seguridad-rls H2.S1.M10 |
| D4 | Recurso ajeno en CU-03 | 404 sin código nuevo (no revela existencia) | ejec6-rls-otros-servicios H6.S4.M4 |
| D5 | Retiro del socio | Verificación extra (step-up) en TODOS los retiros, sin umbral | portal del socio (step-up v3) |
| D6 | Roles internos del backoffice | Los 20 roles internos de AtlasBackend con su reparto de permisos | acceso-por-correo-y-backoffice H5.S1.M1 |
| D7 | Solicitudes de ingreso sin respuesta | Escalan al backoffice a las 48 h (fecha de escalamiento en el modelo) | backoffice-carril-a H7.S4.M1 |
| D8 | GRANT de cada servicio | Se generan en `scripts/generar_ddl.py` | ejec6-rls-otros-servicios H3.M2 |
| D9 | Lecturas de datos sensibles en el backoffice | Se registran desde el servidor (regla 90.2.7) | backoffice-carril-a H7.S5.M1 |
| D10 | Arenas | Conteo agregado por etapa y resumen de cierre de grupo (solo agregados) | arenas-e-inicio-75 H2.S2.M1 |
| D11 | Voz en la app | No por ahora: se descarta | portar-comportamiento-atlas H5.S1.M1 |
| D12 | Subastas de cupo | Se retiran: primero del contrato, después de la base (expandir/contraer, con respaldo) | tanda2-l2 H1.S1.M2 |
| D13 | Aval entre participantes | Retirado (410) | tanda2-l2 H1.S3.M6 |
| D14 | Tipo de cambio del tarifario | Oficial del BCB, guardado con fecha y fuente | tanda2-l3l5 H1.S2.M8 |
| D15 | Marketplace F5 (meta con producto, turno temprano, comisión al comercio) | Después del piloto | plan-correcciones H5.S1.M2, M4, M5 |
| D16 | 5 filas de la campaña «superadas» | DESCARTADO, cada una con la ruta que la reemplaza | campania-cu-principales |
| D17 | Canales de cobro | Se mantienen los 7: no se versiona EntradaCobro; los CHECK de importe ≥ 0 van sin tocar canales | #770 rechazado; f1-integridad-mayor |
| D18 | CI obligatorio en dev | Protección de rama en dev con 10 checks obligatorios (aplicada 2026-12-08) | — |
| D19 | dev → test | Un solo PR cuando entre la tanda, con regresión completa | — |
| D20 | Reclonado de 4 máquinas y ticket refs/pull | El orquestador entrega comandos y texto; lo ejecuta Pablo | kong-capturas-microservicios H1.S3.M5 |

Siguen sin decidir (no son de código): asesor jurídico, proveedores, capital y límite, responsable fiscal,
piloto y métricas, opinión de Cumplimiento (endurecimiento-integral H15–H16, plan-correcciones H3.S3.M8, H3.S8.M6).
