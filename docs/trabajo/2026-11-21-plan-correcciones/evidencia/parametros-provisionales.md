# Inventario de parámetros financieros vigentes — para aprobación de Pablo

> **Estado: PROVISIONAL — sin firma.** Plan: `PLAN.md` H3.S8.M6 · Decisión D32 (Pablo, 2026-12-09): los parámetros financieros son **provisionales del piloto, firmados por Pablo (fuente: Pablo, fecha) y confirmados luego por Cumplimiento**.

Este archivo lo genera `evidencia/generar-parametros-provisionales.py` leyendo los seeders y los `application.yml` **tal como están hoy**: no se inventó ni se corrigió ningún valor. Para firmar: completar la columna *Decisión* (`APRUEBO` / `CAMBIO A <valor>` / `RECHAZO`), el nombre y la fecha al pie. Un valor sin firma sigue siendo provisional.

Totales: **189** valores en seeders · **7** parámetros del catálogo sin valor cargado · **68** claves de configuración de servicio · **4** valores escritos en código.

## 1. Valores cargados en seeders (`infra/seeders/minimos`)

| ID | Parámetro | Valor actual | Dónde vive | Procedencia declarada en el origen | Decisión de Pablo |
|---|---|---|---|---|---|
| P001 | politica_billetera · GENERAL_BOB / BOB | dias_inactividad_para_limitar=365; requiere_mfa_desde=500.0; ventana_enfriamiento_retiro_horas=24; dias_vigencia_retencion=30; permite_saldo_negativo=false; permite_transferencia_p2p=true | `infra/seeders/minimos/02-politicas.json:13` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P002 | politica_redondeo · BOB_COMISION / BOB | unidad_minima=0.1; modo=MAS_CERCANO; aplica_a=COMISION | `infra/seeders/minimos/02-politicas.json:35` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P003 | politica_redondeo · BOB_IMPUESTO / BOB | unidad_minima=0.01; modo=MAS_CERCANO; aplica_a=IMPUESTO | `infra/seeders/minimos/02-politicas.json:42` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P004 | politica_redondeo · BOB_TOTAL / BOB | unidad_minima=0.1; modo=MAS_CERCANO; aplica_a=TOTAL | `infra/seeders/minimos/02-politicas.json:49` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P005 | politica_mora | dias_gracia=3; tipo_recargo=PORCENTUAL; valor_recargo=2.0; tope_recargo=100.0; dias_para_mora_grave=15; dias_para_incumplimiento=30; aplica_automatico=true | `infra/seeders/minimos/02-politicas.json:65` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P006 | limite_operativo_billetera · SALDO_MAXIMO / SIMPLIFICADA / OPERACION | monto_maximo=2000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:12` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P007 | limite_operativo_billetera · SALDO_MAXIMO / ESTANDAR / OPERACION | monto_maximo=5000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:12` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P008 | limite_operativo_billetera · SALDO_MAXIMO / AMPLIADA / OPERACION | monto_maximo=20000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:12` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P009 | limite_operativo_billetera · SALDO_MAXIMO / REFORZADA / OPERACION | monto_maximo=50000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:12` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P010 | limite_operativo_billetera · RECARGA / SIMPLIFICADA / OPERACION | monto_maximo=1000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:64` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P011 | limite_operativo_billetera · RECARGA / SIMPLIFICADA / MES | monto_maximo=6000; cantidad_maxima=20; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:64` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P012 | limite_operativo_billetera · RETIRO / SIMPLIFICADA / OPERACION | monto_maximo=1000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P013 | limite_operativo_billetera · RETIRO / SIMPLIFICADA / DIA | monto_maximo=2000; cantidad_maxima=3; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P014 | limite_operativo_billetera · RETIRO / SIMPLIFICADA / MES | monto_maximo=6000; cantidad_maxima=20; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P015 | limite_operativo_billetera · TRANSFERENCIA / SIMPLIFICADA / OPERACION | monto_maximo=1000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:129` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P016 | limite_operativo_billetera · TRANSFERENCIA / SIMPLIFICADA / MES | monto_maximo=6000; cantidad_maxima=30; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:129` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P017 | limite_operativo_billetera · APORTE / SIMPLIFICADA / OPERACION | monto_maximo=1000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:155` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P018 | limite_operativo_billetera · APORTE / SIMPLIFICADA / MES | monto_maximo=6000; cantidad_maxima=30; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:155` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P019 | limite_operativo_billetera · RECARGA / ESTANDAR / OPERACION | monto_maximo=2500; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:64` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P020 | limite_operativo_billetera · RECARGA / ESTANDAR / MES | monto_maximo=25000; cantidad_maxima=60; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:64` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P021 | limite_operativo_billetera · RETIRO / ESTANDAR / OPERACION | monto_maximo=2500; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P022 | limite_operativo_billetera · RETIRO / ESTANDAR / DIA | monto_maximo=7000; cantidad_maxima=5; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P023 | limite_operativo_billetera · RETIRO / ESTANDAR / MES | monto_maximo=25000; cantidad_maxima=60; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P024 | limite_operativo_billetera · TRANSFERENCIA / ESTANDAR / OPERACION | monto_maximo=2500; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:129` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P025 | limite_operativo_billetera · TRANSFERENCIA / ESTANDAR / MES | monto_maximo=25000; cantidad_maxima=90; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:129` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P026 | limite_operativo_billetera · APORTE / ESTANDAR / OPERACION | monto_maximo=2500; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:155` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P027 | limite_operativo_billetera · APORTE / ESTANDAR / MES | monto_maximo=25000; cantidad_maxima=90; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:155` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P028 | limite_operativo_billetera · RECARGA / AMPLIADA / OPERACION | monto_maximo=7000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:64` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P029 | limite_operativo_billetera · RECARGA / AMPLIADA / MES | monto_maximo=80000; cantidad_maxima=200; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:64` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P030 | limite_operativo_billetera · RETIRO / AMPLIADA / OPERACION | monto_maximo=7000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P031 | limite_operativo_billetera · RETIRO / AMPLIADA / DIA | monto_maximo=20000; cantidad_maxima=10; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P032 | limite_operativo_billetera · RETIRO / AMPLIADA / MES | monto_maximo=80000; cantidad_maxima=200; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P033 | limite_operativo_billetera · TRANSFERENCIA / AMPLIADA / OPERACION | monto_maximo=7000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:129` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P034 | limite_operativo_billetera · TRANSFERENCIA / AMPLIADA / MES | monto_maximo=80000; cantidad_maxima=300; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:129` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P035 | limite_operativo_billetera · APORTE / AMPLIADA / OPERACION | monto_maximo=7000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:155` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P036 | limite_operativo_billetera · APORTE / AMPLIADA / MES | monto_maximo=80000; cantidad_maxima=300; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:155` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P037 | limite_operativo_billetera · RECARGA / REFORZADA / OPERACION | monto_maximo=7000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:64` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P038 | limite_operativo_billetera · RECARGA / REFORZADA / MES | monto_maximo=150000; cantidad_maxima=300; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:64` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P039 | limite_operativo_billetera · RETIRO / REFORZADA / OPERACION | monto_maximo=7000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P040 | limite_operativo_billetera · RETIRO / REFORZADA / DIA | monto_maximo=35000; cantidad_maxima=10; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P041 | limite_operativo_billetera · RETIRO / REFORZADA / MES | monto_maximo=150000; cantidad_maxima=300; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:90` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P042 | limite_operativo_billetera · TRANSFERENCIA / REFORZADA / OPERACION | monto_maximo=7000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:129` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P043 | limite_operativo_billetera · TRANSFERENCIA / REFORZADA / MES | monto_maximo=150000; cantidad_maxima=500; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:129` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P044 | limite_operativo_billetera · APORTE / REFORZADA / OPERACION | monto_maximo=7000; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:155` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P045 | limite_operativo_billetera · APORTE / REFORZADA / MES | monto_maximo=150000; cantidad_maxima=500; moneda=BOB | `infra/seeders/minimos/03-limites-operativos.json:155` | PROVISIONAL — confirmar con legal contra el reglamento vigente del BCB y la RNSF |  |
| P046 | tarifario · GENERAL / 1 | moneda_base=BOB; dias_preaviso=30; estado=VIGENTE | `infra/seeders/minimos/04-tarifario.json:86` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P047 | concepto_tarifa · COM_ENTREGA | metodo_calculo=PORCENTUAL; base_calculo=MONTO_BOLSA_BRUTO; valor_porcentual=0.3; monto_minimo=10.0; monto_maximo=50.0; sujeto_obligado=BENEFICIARIO_DEL_TURNO; forma_cobro=DEDUCCION_DE_ENTREGA; momento_cobro=AL_LIQUIDAR_ENTREGA; gravado_iva=true; gravado_it=true | `infra/seeders/minimos/04-tarifario.json:131` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P048 | concepto_tarifa · COM_APORTE | metodo_calculo=GRATUITO; base_calculo=SIN_BASE; sujeto_obligado=PAGADOR_DE_LA_OPERACION; forma_cobro=DEBITO_DE_BILLETERA; momento_cobro=AL_DEVENGAR; gravado_iva=false; gravado_it=false | `infra/seeders/minimos/04-tarifario.json:168` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P049 | concepto_tarifa · COM_RECARGA | metodo_calculo=GRATUITO; base_calculo=SIN_BASE; sujeto_obligado=PAGADOR_DE_LA_OPERACION; forma_cobro=DEBITO_DE_BILLETERA; momento_cobro=AL_DEVENGAR; gravado_iva=false; gravado_it=false | `infra/seeders/minimos/04-tarifario.json:192` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P050 | concepto_tarifa · COM_RETIRO | metodo_calculo=GRATUITO; base_calculo=SIN_BASE; sujeto_obligado=PAGADOR_DE_LA_OPERACION; forma_cobro=DEBITO_DE_BILLETERA; momento_cobro=AL_DEVENGAR; gravado_iva=false; gravado_it=false | `infra/seeders/minimos/04-tarifario.json:216` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P051 | concepto_tarifa · COM_TRANSF | metodo_calculo=GRATUITO; base_calculo=SIN_BASE; sujeto_obligado=PAGADOR_DE_LA_OPERACION; forma_cobro=DEBITO_DE_BILLETERA; momento_cobro=AL_DEVENGAR; gravado_iva=false; gravado_it=false | `infra/seeders/minimos/04-tarifario.json:240` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P052 | concepto_tarifa · COM_INSCRIP | metodo_calculo=GRATUITO; base_calculo=SIN_BASE; sujeto_obligado=PAGADOR_DE_LA_OPERACION; forma_cobro=DEBITO_DE_BILLETERA; momento_cobro=AL_DEVENGAR; gravado_iva=false; gravado_it=false | `infra/seeders/minimos/04-tarifario.json:264` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P053 | regla_tarifa · COM_ENTREGA / 1 | condicion={"tramo": "bolsa pequeña"}; monto_base_desde=0.0; monto_base_hasta=3000.0; valor_porcentual=0.35; monto_minimo=10.0; monto_maximo=50.0 | `infra/seeders/minimos/04-tarifario.json:309` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P054 | regla_tarifa · COM_ENTREGA / 2 | condicion={"tramo": "bolsa media"}; monto_base_desde=3000.01; monto_base_hasta=10000.0; valor_porcentual=0.3; monto_minimo=10.0; monto_maximo=50.0 | `infra/seeders/minimos/04-tarifario.json:309` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P055 | regla_tarifa · COM_ENTREGA / 3 | condicion={"tramo": "bolsa grande"}; monto_base_desde=10000.01; valor_porcentual=0.25; monto_minimo=10.0; monto_maximo=50.0 | `infra/seeders/minimos/04-tarifario.json:309` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P056 | impuesto · IVA | alicuota=0.13; tipo_calculo=INCLUIDO_EN_PRECIO | `infra/seeders/minimos/05-impuestos.json:15` | Ley 843 — verificar vigencia con el área tributaria |  |
| P057 | impuesto · IT | alicuota=0.03; tipo_calculo=SOBRE_PRECIO | `infra/seeders/minimos/05-impuestos.json:29` | Ley 843 — verificar vigencia con el área tributaria |  |
| P058 | umbral_reporte_uif · PCC-01 / a / EFECTIVO | umbral_usd=10000; es_acumulado=false | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. a) — R.A. UIF/050/2026 |  |
| P059 | umbral_reporte_uif · PCC-01 / b / EFECTIVO | umbral_usd=10000; ventana_dias_calendario=10; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. b) — R.A. UIF/050/2026 |  |
| P060 | umbral_reporte_uif · PCC-01 / c / CAMBIO_MONEDA | umbral_usd=5000; es_acumulado=false | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. c) — R.A. UIF/050/2026 |  |
| P061 | umbral_reporte_uif · PCC-01 / d / CAMBIO_MONEDA | umbral_usd=5000; ventana_dias_calendario=5; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. d) — R.A. UIF/050/2026 |  |
| P062 | umbral_reporte_uif · PCC-01 / e / GIRO | umbral_usd=2000; es_acumulado=false | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. e) — R.A. UIF/050/2026 |  |
| P063 | umbral_reporte_uif · PCC-01 / f / GIRO | umbral_usd=2000; ventana_dias_calendario=5; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. f) — R.A. UIF/050/2026 |  |
| P064 | umbral_reporte_uif · PCC-01 / g / REMESA | umbral_usd=1000; es_acumulado=false | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. g) — R.A. UIF/050/2026 |  |
| P065 | umbral_reporte_uif · PCC-01 / h / REMESA | umbral_usd=1000; ventana_dias_calendario=5; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. h) — R.A. UIF/050/2026 |  |
| P066 | umbral_reporte_uif · PCC-01 / i / CARGA_BILLETERA | umbral_usd=1000; ventana_dias_calendario=3; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. i) — R.A. UIF/050/2026 (carga de billetera móvil) |  |
| P067 | umbral_reporte_uif · PCC-01 / i / RETIRO_BILLETERA | umbral_usd=1000; ventana_dias_calendario=3; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:14` | Instructivo EIF art. 52 par. I inc. i) — R.A. UIF/050/2026 (retiro de billetera móvil) |  |
| P068 | umbral_reporte_uif · ROG-01 / a / EFECTIVO | umbral_usd=0; es_acumulado=false | `infra/seeders/minimos/06-umbrales-uif.json:171` | Instructivo EIF art. 53 par. I inc. a) — retiros en efectivo de moneda extranjera, sin umbral |  |
| P069 | umbral_reporte_uif · ROG-02 / b / CAMBIO_MONEDA | umbral_usd=0; es_acumulado=false | `infra/seeders/minimos/06-umbrales-uif.json:186` | Instructivo EIF art. 53 par. I inc. b) — retiros por cambio de moneda extranjera, sin umbral |  |
| P070 | umbral_reporte_uif · ROG-03 / c / ELECTRONICA | umbral_usd=2000; es_acumulado=false | `infra/seeders/minimos/06-umbrales-uif.json:201` | Instructivo EIF art. 53 par. I inc. c) — R.A. UIF/050/2026 |  |
| P071 | umbral_reporte_uif · ROG-03 / d / ELECTRONICA | umbral_usd=10000; ventana_dias_calendario=10; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:201` | Instructivo EIF art. 53 par. I inc. d) — acumulación de operaciones menores a USD 2.000 |  |
| P072 | umbral_reporte_uif · ROG-03 / e / GIRO | umbral_usd=2000; ventana_dias_calendario=1; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:201` | Instructivo EIF art. 53 par. I inc. e) — giro nacional por orden electrónica |  |
| P073 | umbral_reporte_uif · ROG-03 / f / REMESA | umbral_usd=1000; ventana_dias_calendario=1; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:201` | Instructivo EIF art. 53 par. I inc. f) — remesa por orden electrónica |  |
| P074 | umbral_reporte_uif · ROG-03 / g / TRANSFERENCIA_BILLETERA | umbral_usd=1000; ventana_dias_calendario=3; es_acumulado=true | `infra/seeders/minimos/06-umbrales-uif.json:201` | Instructivo EIF art. 53 par. I inc. g) — R.A. UIF/050/2026 (transferencias desde billetera móvil) |  |
| P075 | umbral_reporte_uif · ROG-04 / h / ACTIVO_VIRTUAL | umbral_usd=0; es_acumulado=false | `infra/seeders/minimos/06-umbrales-uif.json:276` | Instructivo EIF art. 53 par. I inc. h) — activos virtuales, según catálogo UIF |  |
| P076 | catalogo_reporte_regulatorio · PCC-01 / UIF | periodicidad=MENSUAL; plazo_dias=15 | `infra/seeders/minimos/07-reportes-regulatorios.json:13` | Instructivo EIF art. 52 par. VIII — remisión hasta el 15 de cada mes |  |
| P077 | catalogo_reporte_regulatorio · ROG-01 / UIF | periodicidad=MENSUAL; plazo_dias=15 | `infra/seeders/minimos/07-reportes-regulatorios.json:24` | Instructivo EIF art. 53 par. III |  |
| P078 | catalogo_reporte_regulatorio · ROG-02 / UIF | periodicidad=MENSUAL; plazo_dias=15 | `infra/seeders/minimos/07-reportes-regulatorios.json:35` | Instructivo EIF art. 53 par. III |  |
| P079 | catalogo_reporte_regulatorio · ROG-03 / UIF | periodicidad=MENSUAL; plazo_dias=15 | `infra/seeders/minimos/07-reportes-regulatorios.json:46` | Instructivo EIF art. 53 par. III |  |
| P080 | catalogo_reporte_regulatorio · ROG-04 / UIF | periodicidad=MENSUAL; plazo_dias=15 | `infra/seeders/minimos/07-reportes-regulatorios.json:57` | Instructivo EIF art. 53 par. III — inactivo: el producto no ofrece activos virtuales |  |
| P081 | catalogo_reporte_regulatorio · ROS / UIF | periodicidad=EVENTUAL; plazo_dias=0 | `infra/seeders/minimos/07-reportes-regulatorios.json:70` | Sin límite de monto; se remite al concluir el análisis |  |
| P082 | catalogo_reporte_regulatorio · RECLAMOS-M / ASFI | periodicidad=MENSUAL; plazo_dias=10 | `infra/seeders/minimos/07-reportes-regulatorios.json:79` | RNSF Libro 4 Título I — Anexo 1 |  |
| P083 | catalogo_reporte_regulatorio · RECLAMOS-A / ASFI | periodicidad=ANUAL; plazo_dias=30 | `infra/seeders/minimos/07-reportes-regulatorios.json:90` | RNSF Libro 4 Título I — Anexo 2 |  |
| P084 | catalogo_reporte_regulatorio · CIRO / ASFI | periodicidad=TRIMESTRAL; plazo_dias=20 | `infra/seeders/minimos/07-reportes-regulatorios.json:101` | RNSF Libro 3 Título V — base de datos de eventos de riesgo operativo |  |
| P085 | catalogo_reporte_regulatorio · ETF-ADEC / ASFI | periodicidad=TRIMESTRAL; plazo_dias=20 | `infra/seeders/minimos/07-reportes-regulatorios.json:112` | Reglamento para Empresas de Tecnología Financiera — Res. ASFI/540/2025 |  |
| P086 | regla_monitoreo_lft · FRACCIONAMIENTO | ventana_evaluacion=3 dias; umbral_monto=1000; umbral_cantidad=3; severidad=ALTA | `infra/seeders/minimos/08-gobierno-y-licencia.json:235` | Tipología de pitufeo — instructivo UIF |  |
| P087 | regla_monitoreo_lft · ENTRADA_SALIDA_INMEDIATA | ventana_evaluacion=1 dia; umbral_monto=500; umbral_cantidad=1; severidad=ALTA | `infra/seeders/minimos/08-gobierno-y-licencia.json:255` | Tipología de uso de la billetera como puente |  |
| P088 | regla_monitoreo_lft · CIRCULARIDAD | ventana_evaluacion=2 dias; umbral_monto=0; umbral_cantidad=2; severidad=MEDIA | `infra/seeders/minimos/08-gobierno-y-licencia.json:275` | Tipología de estructuración |  |
| P089 | regla_monitoreo_lft · GRUPO_PANTALLA | ventana_evaluacion=1 mes; umbral_monto=0; umbral_cantidad=0; severidad=ALTA | `infra/seeders/minimos/08-gobierno-y-licencia.json:295` | Tipología específica del producto |  |
| P090 | regla_monitoreo_lft · DESVIO_PERFIL | ventana_evaluacion=1 mes; umbral_monto=0; umbral_cantidad=0; severidad=MEDIA | `infra/seeders/minimos/08-gobierno-y-licencia.json:314` | Instructivo EIF — perfil transaccional |  |
| P091 | regla_antifraude · RETIRO_INSTRUMENTO_NUEVO | expresion={"instrumento_creado_hace_horas": {"<": 24}, "operacion": "RETIRO"}; accion=RECHAZAR; umbral_puntaje=90 | `infra/seeders/minimos/09-reglas-operativas.json:93` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P092 | regla_antifraude · DISPOSITIVO_NUEVO_MONTO_ALTO | expresion={"dispositivo_confiable": false, "monto": {">": 2000}}; accion=DESAFIAR_MFA; umbral_puntaje=60 | `infra/seeders/minimos/09-reglas-operativas.json:110` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P093 | regla_antifraude · VELOCIDAD_RETIROS | expresion={"operacion": "RETIRO", "cantidad_en_ventana": {">": 3}, "ventana_minutos": 60}; accion=REVISAR; umbral_puntaje=70 | `infra/seeders/minimos/09-reglas-operativas.json:127` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P094 | regla_antifraude · CAMBIO_CREDENCIAL_Y_RETIRO | expresion={"credencial_cambiada_hace_horas": {"<": 24}, "operacion": "RETIRO"}; accion=REVISAR; umbral_puntaje=80 | `infra/seeders/minimos/09-reglas-operativas.json:145` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P095 | regla_antifraude · GEO_INUSUAL | expresion={"pais_distinto_al_habitual": true}; accion=DESAFIAR_MFA; umbral_puntaje=50 | `infra/seeders/minimos/09-reglas-operativas.json:162` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P096 | proveedor_pago · QR_INTEROP | comision_fija=0.0; comision_porcentual=0.35; prioridad=1 | `infra/seeders/minimos/14-proveedores-externos.json:16` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P097 | proveedor_pago · ACH_INTERBANCARIA | comision_fija=2.5; comision_porcentual=0.0; prioridad=2 | `infra/seeders/minimos/14-proveedores-externos.json:29` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P098 | proveedor_pago · BILLETERA_TERCERO | comision_fija=1.0; comision_porcentual=0.5; prioridad=3 | `infra/seeders/minimos/14-proveedores-externos.json:42` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P099 | proveedor_pago · TARJETA_ADQUIRENCIA | comision_fija=0.0; comision_porcentual=2.85; prioridad=5 | `infra/seeders/minimos/14-proveedores-externos.json:55` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P100 | proveedor_pago · BANCO_CUSTODIO | comision_fija=0.0; comision_porcentual=0.0; prioridad=9 | `infra/seeders/minimos/14-proveedores-externos.json:68` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P101 | requisito_habilitacion · HAB_APRENDIZ_KYC | tipo=KYC; valor_minimo=1.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:14` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P102 | requisito_habilitacion · HAB_APRENDIZ_ANTIGUEDAD | tipo=ANTIGUEDAD; valor_minimo=3.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:15` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P103 | requisito_habilitacion · HAB_APRENDIZ_REPUTACION | tipo=REPUTACION; valor_minimo=600.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:16` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P104 | requisito_habilitacion · HAB_APRENDIZ_CAPACITACION | tipo=CAPACITACION; valor_minimo=1.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:17` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P105 | requisito_habilitacion · HAB_ESTANDAR_ANTIGUEDAD | tipo=ANTIGUEDAD; valor_minimo=6.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:18` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P106 | requisito_habilitacion · HAB_ESTANDAR_REPUTACION | tipo=REPUTACION; valor_minimo=650.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:19` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P107 | requisito_habilitacion · HAB_ESTANDAR_CAPACITACION | tipo=CAPACITACION; valor_minimo=2.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:20` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P108 | requisito_habilitacion · HAB_SENIOR_ANTIGUEDAD | tipo=ANTIGUEDAD; valor_minimo=12.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:21` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P109 | requisito_habilitacion · HAB_SENIOR_REPUTACION | tipo=REPUTACION; valor_minimo=720.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:22` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P110 | requisito_habilitacion · HAB_SENIOR_GARANTIA | tipo=GARANTIA_ECONOMICA; valor_minimo=2000.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:23` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P111 | requisito_habilitacion · HAB_MAESTRO_ANTIGUEDAD | tipo=ANTIGUEDAD; valor_minimo=24.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:24` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P112 | requisito_habilitacion · HAB_MAESTRO_REPUTACION | tipo=REPUTACION; valor_minimo=800.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:25` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P113 | requisito_habilitacion · HAB_MAESTRO_GARANTIA | tipo=GARANTIA_ECONOMICA; valor_minimo=5000.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:26` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P114 | requisito_habilitacion · HAB_MAESTRO_CAPACITACION | tipo=CAPACITACION; valor_minimo=3.0; es_obligatorio=true | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:27` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P115 | criterio_emparejamiento | reputacion_minima=600.0; max_morosos_por_grupo=1; peso_reputacion=0.4; peso_monto=0.25; peso_historial_comun=0.2; peso_geografia=0.15 | `infra/seeders/minimos/17-organizador-y-emparejamiento.json:43` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P116 | politica_sancion · v1 | plazo_descargo_dias=5; plazo_apelacion_dias=5; prescribe_en_dias=365 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:20` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P117 | matriz_sancion · APORTE_ATRASADO / LEVE / 1 | tipo_sancion=ADVERTENCIA; valor=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:33` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P118 | matriz_sancion · APORTE_ATRASADO / LEVE / 2 | tipo_sancion=AFECTACION_REPUTACION; valor=25.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:33` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P119 | matriz_sancion · APORTE_ATRASADO / MODERADA / 3 | tipo_sancion=SUSPENSION_DE_VOTO; valor=0.0; duracion_dias=30 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:33` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P120 | matriz_sancion · APORTE_PARCIAL / LEVE / 1 | tipo_sancion=ADVERTENCIA; valor=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:36` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P121 | matriz_sancion · APORTE_PARCIAL / MODERADA / 2 | tipo_sancion=AFECTACION_REPUTACION; valor=40.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:36` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P122 | matriz_sancion · PAGO_RECHAZADO_O_REVERSADO / LEVE / 1 | tipo_sancion=ADVERTENCIA; valor=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:38` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P123 | matriz_sancion · PAGO_RECHAZADO_O_REVERSADO / MODERADA / 2 | tipo_sancion=RESTRICCION_NUEVOS_GRUPOS; valor=0.0; duracion_dias=60 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:38` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P124 | matriz_sancion · APORTE_IMPAGO / MODERADA / 1 | tipo_sancion=AFECTACION_REPUTACION; valor=60.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:51` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P125 | matriz_sancion · APORTE_IMPAGO / GRAVE / 2 | tipo_sancion=RETENCION_DE_ENTREGA; valor=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:51` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P126 | matriz_sancion · APORTE_IMPAGO / GRAVE / 3 | tipo_sancion=PERDIDA_DE_PRIORIDAD_DE_TURNO; valor=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:51` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P127 | matriz_sancion · APORTE_IMPAGO / CRITICA / 4 | tipo_sancion=EXPULSION_DEL_GRUPO; valor=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:51` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P128 | matriz_sancion · INCUMPLIMIENTO_PLAN_REGULARIZACION / GRAVE / 1 | tipo_sancion=RETENCION_DE_ENTREGA; valor=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:55` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P129 | matriz_sancion · INCUMPLIMIENTO_PLAN_REGULARIZACION / GRAVE / 2 | tipo_sancion=RESTRICCION_NUEVOS_GRUPOS; valor=0.0; duracion_dias=180 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:55` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P130 | matriz_sancion · ABANDONO_DE_GRUPO / GRAVE / 1 | tipo_sancion=AFECTACION_REPUTACION; valor=200.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:57` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P131 | matriz_sancion · ABANDONO_DE_GRUPO / CRITICA / 2 | tipo_sancion=INHABILITACION_PLATAFORMA; valor=0.0; duracion_dias=365 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:57` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P132 | matriz_sancion · BENEFICIARIO_NO_CONTINUA_APORTANDO / GRAVE / 1 | tipo_sancion=RESTRICCION_NUEVOS_GRUPOS; valor=0.0; duracion_dias=365 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:59` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P133 | matriz_sancion · BENEFICIARIO_NO_CONTINUA_APORTANDO / CRITICA / 2 | tipo_sancion=INHABILITACION_PLATAFORMA; valor=0.0; duracion_dias=730 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:59` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P134 | matriz_sancion · INCUMPLIMIENTO_AVAL / GRAVE / 1 | tipo_sancion=AFECTACION_REPUTACION; valor=150.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:61` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P135 | matriz_sancion · INCUMPLIMIENTO_ORGANIZADOR / GRAVE / 1 | tipo_sancion=RESTRICCION_NUEVOS_GRUPOS; valor=0.0; duracion_dias=180 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:62` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P136 | matriz_sancion · COMPROBANTE_FALSO / CRITICA / 1 | tipo_sancion=INHABILITACION_PLATAFORMA; valor=0.0; duracion_dias=1095 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:74` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P137 | matriz_sancion · FRAUDE_CONFIRMADO / CRITICA / 1 | tipo_sancion=INHABILITACION_PLATAFORMA; valor=0.0; duracion_dias=3650 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:75` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P138 | matriz_sancion · USO_INDEBIDO_DE_LA_PLATAFORMA / GRAVE / 1 | tipo_sancion=RESTRICCION_NUEVOS_GRUPOS; valor=0.0; duracion_dias=90 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:76` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P139 | matriz_sancion · USO_INDEBIDO_DE_LA_PLATAFORMA / CRITICA / 2 | tipo_sancion=INHABILITACION_PLATAFORMA; valor=0.0; duracion_dias=365 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:76` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P140 | estrategia_cobranza · PREVENTIVA | dias_mora_desde=-3; dias_mora_hasta=0; frecuencia_dias=3; permite_quita=false; quita_maxima_porcentaje=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:88` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P141 | estrategia_cobranza · TEMPRANA | dias_mora_desde=1; dias_mora_hasta=7; frecuencia_dias=2; permite_quita=false; quita_maxima_porcentaje=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:88` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P142 | estrategia_cobranza · ADMINISTRATIVA | dias_mora_desde=8; dias_mora_hasta=30; frecuencia_dias=5; permite_quita=false; quita_maxima_porcentaje=0.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:89` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P143 | estrategia_cobranza · PREJUDICIAL | dias_mora_desde=31; dias_mora_hasta=90; frecuencia_dias=15; permite_quita=true; quita_maxima_porcentaje=20.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:90` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P144 | estrategia_cobranza · JUDICIAL | dias_mora_desde=91; dias_mora_hasta=365; frecuencia_dias=30; permite_quita=true; quita_maxima_porcentaje=40.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:91` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P145 | estrategia_cobranza · CASTIGO | dias_mora_desde=366; dias_mora_hasta=1095; frecuencia_dias=90; permite_quita=true; quita_maxima_porcentaje=70.0 | `infra/seeders/minimos/18-sanciones-y-cobranza.json:92` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P146 | umbral_operativo · SALDO_MAXIMO / NINGUNO | monto_maximo=0.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:208` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P147 | umbral_operativo · SALDO_MAXIMO / BASICO | monto_maximo=2000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:208` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P148 | umbral_operativo · SALDO_MAXIMO / INTERMEDIO | monto_maximo=5000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:208` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P149 | umbral_operativo · SALDO_MAXIMO / COMPLETO | monto_maximo=50000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:208` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P150 | umbral_operativo · RECARGA_OPERACION / NINGUNO | monto_maximo=0.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:212` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P151 | umbral_operativo · RECARGA_OPERACION / BASICO | monto_maximo=1000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:212` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P152 | umbral_operativo · RECARGA_OPERACION / INTERMEDIO | monto_maximo=2500.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:212` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P153 | umbral_operativo · RECARGA_OPERACION / COMPLETO | monto_maximo=20000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:212` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P154 | umbral_operativo · RETIRO_OPERACION / NINGUNO | monto_maximo=0.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:216` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P155 | umbral_operativo · RETIRO_OPERACION / BASICO | monto_maximo=1000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:216` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P156 | umbral_operativo · RETIRO_OPERACION / INTERMEDIO | monto_maximo=2500.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:216` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P157 | umbral_operativo · RETIRO_OPERACION / COMPLETO | monto_maximo=20000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:216` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P158 | umbral_operativo · TRANSFERENCIA_P2P_DIA / NINGUNO | monto_maximo=0.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:220` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P159 | umbral_operativo · TRANSFERENCIA_P2P_DIA / BASICO | monto_maximo=500.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:220` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P160 | umbral_operativo · TRANSFERENCIA_P2P_DIA / INTERMEDIO | monto_maximo=2000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:220` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P161 | umbral_operativo · TRANSFERENCIA_P2P_DIA / COMPLETO | monto_maximo=10000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:220` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P162 | umbral_operativo · EFECTIVO_DIA / NINGUNO | monto_maximo=0.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:224` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P163 | umbral_operativo · EFECTIVO_DIA / BASICO | monto_maximo=700.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:224` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P164 | umbral_operativo · EFECTIVO_DIA / INTERMEDIO | monto_maximo=2000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:224` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P165 | umbral_operativo · EFECTIVO_DIA / COMPLETO | monto_maximo=7000.0; moneda=BOB | `infra/seeders/minimos/19-reportes-y-retencion.json:224` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P166 | regla_cumplimiento · UMBRAL_OPERACION_UNICA | umbral=10000.0; severidad=MEDIA | `infra/seeders/minimos/19-reportes-y-retencion.json:187` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P167 | regla_cumplimiento · UMBRAL_ACUMULADO_10D | umbral=10000.0; ventana_horas=240; severidad=ALTA | `infra/seeders/minimos/19-reportes-y-retencion.json:188` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P168 | regla_cumplimiento · FRACCIONAMIENTO_90 | umbral=10000.0; ventana_horas=240; severidad=ALTA | `infra/seeders/minimos/19-reportes-y-retencion.json:189` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P169 | regla_cumplimiento · VELOCIDAD_RECARGAS | umbral=10.0; ventana_horas=24; severidad=MEDIA | `infra/seeders/minimos/19-reportes-y-retencion.json:190` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P170 | regla_cumplimiento · ENTRADA_SALIDA_INMEDIATA | ventana_horas=2; severidad=ALTA | `infra/seeders/minimos/19-reportes-y-retencion.json:191` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P171 | regla_cumplimiento · COINCIDENCIA_LISTA_RESTRICTIVA | umbral=0.95; severidad=CRITICA | `infra/seeders/minimos/19-reportes-y-retencion.json:192` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P172 | regla_cumplimiento · COINCIDENCIA_LISTA_PARCIAL | umbral=0.8; severidad=ALTA | `infra/seeders/minimos/19-reportes-y-retencion.json:193` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P173 | regla_cumplimiento · RED_MISMO_DISPOSITIVO | umbral=5.0; ventana_horas=168; severidad=ALTA | `infra/seeders/minimos/19-reportes-y-retencion.json:194` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P174 | regla_cumplimiento · RED_MISMO_INSTRUMENTO | umbral=3.0; severidad=ALTA | `infra/seeders/minimos/19-reportes-y-retencion.json:195` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P175 | regla_cumplimiento · DESVIO_PERFIL_TRANSACCIONAL | umbral=3.0; ventana_horas=720; severidad=MEDIA | `infra/seeders/minimos/19-reportes-y-retencion.json:196` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P176 | regla_cumplimiento · PEP_OPERACION_RELEVANTE | umbral=5000.0; severidad=ALTA | `infra/seeders/minimos/19-reportes-y-retencion.json:197` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P177 | politica_medida_cuenta · 2026-11-24 | plazo_descargo_dias_habiles=5; plazo_apelacion_dias_habiles=5; prescribe_en_meses=12; duracion_maxima_suspension_dias=90 | `infra/seeders/minimos/26-politica-medida-cuenta.json:14` | Decisión de negocio de Pablo del 2026-11-24 (CU-134, D-3); sin fuente normativa |  |
| P178 | politica_medida_cuenta · 2026-11-25 | plazo_descargo_dias_habiles=5; plazo_apelacion_dias_habiles=5; plazo_resolucion_apelacion_dias_habiles=10; prescribe_en_meses=12; duracion_maxima_suspension_dias=90 | `infra/seeders/minimos/26-politica-medida-cuenta.json:24` | Decisión de negocio de Pablo del 2026-11-25 (CU-134, A-3); sin fuente normativa |  |
| P179 | desbloqueo_etapa · RECUPERACION | cupos_max=5; aporte_max=100.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:119` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P180 | desbloqueo_etapa · INICIAL | cupos_max=6; aporte_max=200.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:120` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P181 | desbloqueo_etapa · EN_MARCHA | cupos_max=8; aporte_max=300.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:121` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P182 | desbloqueo_etapa · CONSTANTE | cupos_max=10; aporte_max=500.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:98` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P183 | desbloqueo_etapa · PUNTUAL | cupos_max=12; aporte_max=700.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:102` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P184 | desbloqueo_etapa · COMPROMETIDO | cupos_max=15; aporte_max=1000.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:108` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P185 | desbloqueo_etapa · SOLIDO | cupos_max=18; aporte_max=1500.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:125` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P186 | desbloqueo_etapa · DESTACADO | cupos_max=20; aporte_max=2000.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:126` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P187 | desbloqueo_etapa · EXPERTO | cupos_max=24; aporte_max=3000.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:127` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P188 | desbloqueo_etapa · EJEMPLAR | cupos_max=30; aporte_max=4000.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:128` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |
| P189 | desbloqueo_etapa · PILAR | cupos_max=40; aporte_max=5000.00; moneda=BOB; estado=PROPUESTO | `infra/seeders/minimos/16-reputacion-y-scoring.json:129` | SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente) |  |

## 2. Parámetros definidos pero SIN valor (el seeder trae solo código y unidad)

Los cargan Pablo y Cumplimiento en backoffice con cuatro ojos (`version_parametro`, R-TAR-14). Hoy **no tienen valor**: no se propone ninguno. Fuente: `infra/seeders/minimos/25-parametros-financieros.json`.

| Código | Unidad | Descripción | Valor que fija Pablo | Fuente / fecha |
|---|---|---|---|---|
| `APORTE_FONDO_GRUPO` | PORCENTAJE | Aporte al fondo del grupo con cada cuota (modelo A, A1), por nivel de puntualidad |  |  |
| `REDUCCION_APORTE_GRUPO_PERFECTO` | PORCENTAJE | Reducción del aporte al fondo cuando el grupo repite tras un «Grupo perfecto» (D4) |  |  |
| `DIAS_DE_GRACIA` | DIAS | Días de gracia antes de la cobertura del fondo y del recargo (A3, R1) |  |  |
| `TASA_DE_RECARGO` | PORCENTAJE | Tasa del recargo por mora (R1) |  |  |
| `TOPE_DEL_RECARGO` | PORCENTAJE | Tope del recargo por mora, como porcentaje del aporte en mora (R1) |  |  |
| `UMBRAL_DE_SOLVENCIA_DEL_FONDO` | PORCENTAJE | Umbral de solvencia del fondo, como porcentaje del fondo sobre el pozo comprometido |  |  |
| `UMBRAL_DE_DISOLUCION_POR_MORA` | CONTEO | Umbral de disolución automática, como cantidad de cuotas impagas del grupo (A8) |  |  |

## 3. Configuración de servicio (`application.yml`)

Claves con plazos, topes, límites, ventanas o porcentajes. Si el valor es `${VAR:defecto}` el valor vigente es el defecto salvo que el despliegue defina la variable.

| Clave | Valor | Dónde vive | Comentario del origen | Decisión de Pablo |
|---|---|---|---|---|
| `aportaya.reembolso.plazo-de-disputa` | `P7D` | `servicios/aportes/src/main/resources/application.yml:78` | sin comentario |  |
| `aportaya.proveedores.umbral-de-salud` | `70` | `servicios/aportes/src/main/resources/application.yml:83` | sin comentario |  |
| `auditoria.reportes.horas-de-vigencia` | `72` | `servicios/auditoria/src/main/resources/application.yml:61` | sin comentario |  |
| `auditoria.reportes.tope-de-descargas` | `3` | `servicios/auditoria/src/main/resources/application.yml:64` | sin comentario |  |
| `auditoria.reportes.tope-de-segundos` | `30` | `servicios/auditoria/src/main/resources/application.yml:68` | sin comentario |  |
| `auditoria.derechos.dias-habiles-de-respuesta` | `15` | `servicios/auditoria/src/main/resources/application.yml:72` | sin comentario |  |
| `aportaya.outbox.intentos-maximos` | `10` | `servicios/conversaciones/src/main/resources/application.yml:33` | sin comentario |  |
| `aportaya.outbox.backoff-tope` | `PT5M` | `servicios/conversaciones/src/main/resources/application.yml:35` | sin comentario |  |
| `aportaya.requerimientos.minimo-de-caracteres-de-alcance` | `10` | `servicios/cumplimiento/src/main/resources/application.yml:63` | sin comentario |  |
| `aportaya.oficial.dias-para-comunicar` | `5` | `servicios/cumplimiento/src/main/resources/application.yml:68` | sin comentario |  |
| `aportaya.oficial.plazo-de-capacitacion` | `90` | `servicios/cumplimiento/src/main/resources/application.yml:69` | sin comentario |  |
| `aportaya.reclamos.dias-habiles-de-respuesta` | `5` | `servicios/cumplimiento/src/main/resources/application.yml:72` | sin comentario |  |
| `aportaya.reclamos.maximo-dias-de-prorroga` | `10` | `servicios/cumplimiento/src/main/resources/application.yml:73` | sin comentario |  |
| `aportaya.reclamos.dias-para-elevar` | `30` | `servicios/cumplimiento/src/main/resources/application.yml:74` | sin comentario |  |
| `aportaya.continuidad.dias-para-regularizar` | `30` | `servicios/cumplimiento/src/main/resources/application.yml:76` | sin comentario |  |
| `cumplimiento.riesgos.dias-de-regularizacion` | `30` | `servicios/cumplimiento/src/main/resources/application.yml:95` | sin comentario |  |
| `cumplimiento.riesgos.tope-por-corrida` | `200` | `servicios/cumplimiento/src/main/resources/application.yml:98` | sin comentario |  |
| `cumplimiento.incidentes.dias-de-regularizacion` | `15` | `servicios/cumplimiento/src/main/resources/application.yml:102` | sin comentario |  |
| `cumplimiento.incidentes.tope-por-corrida` | `200` | `servicios/cumplimiento/src/main/resources/application.yml:104` | sin comentario |  |
| `cumplimiento.caso-lft.dias-plazo` | `30` | `servicios/cumplimiento/src/main/resources/application.yml:111` | sin comentario |  |
| `cumplimiento.cribado.umbral-similitud` | `0.9` | `servicios/cumplimiento/src/main/resources/application.yml:120` | sin comentario |  |
| `aportaya.cuentas.maximo-por-usuario` | `3` | `servicios/entregas/src/main/resources/application.yml:70` | sin comentario |  |
| `aportaya.cuentas.enfriamiento` | `PT24H` | `servicios/entregas/src/main/resources/application.yml:73` | sin comentario |  |
| `aportaya.desembolso.intentos-maximos` | `3` | `servicios/entregas/src/main/resources/application.yml:97` | sin comentario |  |
| `aportaya.incumplimiento.plazo-de-descargo` | `P5D` | `servicios/garantia/src/main/resources/application.yml:72` | sin comentario |  |
| `aportaya.grupo.kyc-minimo` | `BASICO` | `servicios/grupos/src/main/resources/application.yml:63` | sin comentario |  |
| `aportaya.grupo.reputacion-minima` | `40` | `servicios/grupos/src/main/resources/application.yml:64` | sin comentario |  |
| `aportaya.grupo.tope-de-reenvios-de-invitacion` | `3` | `servicios/grupos/src/main/resources/application.yml:65` | sin comentario |  |
| `aportaya.grupos.quorum-por-omision` | `0.600` | `servicios/grupos/src/main/resources/application.yml:76` | sin comentario |  |
| `aportaya.grupos.maximo-de-participaciones` | `${MAXIMO_DE_PARTICIPACIONES:4}` | `servicios/grupos/src/main/resources/application.yml:85` | sin comentario |  |
| `aportaya.grupos.enlace-del-grupo.vigencia-dias` | `7` | `servicios/grupos/src/main/resources/application.yml:88` | sin comentario |  |
| `aportaya.grupos.inicio.porcentaje` | `75` | `servicios/grupos/src/main/resources/application.yml:92` | sin comentario |  |
| `aportaya.grupos.transparencia.maximo-por-consulta` | `60` | `servicios/grupos/src/main/resources/application.yml:97` | sin comentario |  |
| `aportaya.acceso.intentos-maximos` | `5` | `servicios/identidad/src/main/resources/application.yml:116` | sin comentario |  |
| `aportaya.acceso.vigencia-sesion` | `PT8H` | `servicios/identidad/src/main/resources/application.yml:118` | sin comentario |  |
| `aportaya.outbox.intentos-maximos` | `10` | `servicios/inversiones/src/main/resources/application.yml:35` | sin comentario |  |
| `aportaya.outbox.backoff-tope` | `PT5M` | `servicios/inversiones/src/main/resources/application.yml:37` | sin comentario |  |
| `aportaya.inversiones.valor-cuota.tolerancia-dias` | `3` | `servicios/inversiones/src/main/resources/application.yml:71` | tecnico, no comercial: cuantos dias de antiguedad tolera la pantalla sin avisar |  |
| `aportaya.inversiones.instrucciones.reintento.tope` | `PT1H` | `servicios/inversiones/src/main/resources/application.yml:78` | sin comentario |  |
| `aportaya.inversiones.trabajos.plazo-maximo` | `PT45S` | `servicios/inversiones/src/main/resources/application.yml:91` | sin comentario |  |
| `aportaya.outbox.intentos-maximos` | `10` | `servicios/kyc/src/main/resources/application.yml:35` | sin comentario |  |
| `aportaya.outbox.backoff-tope` | `PT5M` | `servicios/kyc/src/main/resources/application.yml:37` | sin comentario |  |
| `aportaya.notificaciones.consultas.tiempo-maximo` | `PT2S` | `servicios/notificaciones/src/main/resources/application.yml:60` | lectura por intento |  |
| `aportaya.notificaciones.push.tiempo-maximo` | `PT5S` | `servicios/notificaciones/src/main/resources/application.yml:78` | sin comentario |  |
| `aportaya.webhook.ventana` | `PT5M` | `servicios/notificaciones/src/main/resources/application.yml:100` | sin comentario |  |
| `aportaya.proveedores.umbral-de-salud` | `70` | `servicios/notificaciones/src/main/resources/application.yml:105` | sin comentario |  |
| `aportaya.envios.tiempo-maximo-del-proveedor` | `PT2S` | `servicios/notificaciones/src/main/resources/application.yml:118` | sin comentario |  |
| `aportaya.recarga.vigencia-de-la-orden` | `PT30M` | `servicios/nucleo-financiero/src/main/resources/application.yml:54` | sin comentario |  |
| `aportaya.qr.vigencia-del-dinamico` | `PT15M` | `servicios/nucleo-financiero/src/main/resources/application.yml:75` | lo que vive un QR dinamico antes de vencer |  |
| `aportaya.billetera.tope-de-movimientos` | `100` | `servicios/nucleo-financiero/src/main/resources/application.yml:84` | sin comentario |  |
| `aportaya.socios.retiros.enfriamiento` | `${SOCIOS_RETIROS_ENFRIAMIENTO:PT72H}` | `servicios/nucleo-financiero/src/main/resources/application.yml:106` | sin comentario |  |
| `aportaya.socios.retiros.minimo` | `"0.00"` | `servicios/nucleo-financiero/src/main/resources/application.yml:107` | sin comentario |  |
| `aportaya.socios.retiros.comision` | `"0.00"` | `servicios/nucleo-financiero/src/main/resources/application.yml:108` | sin comentario |  |
| `aportaya.organizador.limite-inicial-de-grupos` | `2` | `servicios/organizador/src/main/resources/application.yml:54` | sin comentario |  |
| `aportaya.organizador.limite-inicial-de-monto` | `30000.00` | `servicios/organizador/src/main/resources/application.yml:55` | sin comentario |  |
| `aportaya.organizador.umbral-de-ascenso` | `85.00` | `servicios/organizador/src/main/resources/application.yml:56` | sin comentario |  |
| `aportaya.organizador.umbral-de-descenso` | `50.00` | `servicios/organizador/src/main/resources/application.yml:57` | sin comentario |  |
| `aportaya.organizador.plazo-para-apelar` | `P10D` | `servicios/organizador/src/main/resources/application.yml:58` | sin comentario |  |
| `aportaya.organizador.tope-de-bandeja` | `100` | `servicios/organizador/src/main/resources/application.yml:60` | sin comentario |  |
| `aportaya.automatizacion.intentos-maximos` | `3` | `servicios/organizador/src/main/resources/application.yml:62` | sin comentario |  |
| `aportaya.publicidad.compras.dias-de-retencion` | `7` | `servicios/publicidad/src/main/resources/application.yml:50` | sin comentario |  |
| `aportaya.socios.kyb.nivel-kyc-minimo` | `${SOCIOS_KYB_NIVEL_KYC_MINIMO:INTERMEDIO}` | `servicios/publicidad/src/main/resources/application.yml:75` | sin comentario |  |
| `aportaya.devengo.dias-para-cobrar` | `30` | `servicios/tarifas/src/main/resources/application.yml:33` | sin comentario |  |
| `aportaya.facturacion.plazo-tras-el-cierre` | `PT48H` | `servicios/tarifas/src/main/resources/application.yml:42` | sin comentario |  |
| `aportaya.comisiones.vigencia-de-cotizacion` | `PT15M` | `servicios/tarifas/src/main/resources/application.yml:50` | sin comentario |  |
| `aportaya.tarifas.tipo-cambio.antiguedad-maxima-dias` | `${TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS:5}` | `servicios/tarifas/src/main/resources/application.yml:57` | sin comentario |  |
| `aportaya.insignias.desempeno-minimo-de-organizador` | `80` | `servicios/transparencia/src/main/resources/application.yml:34` | sin comentario |  |
| `aportaya.etapas.maximo-de-personas` | `60` | `servicios/transparencia/src/main/resources/application.yml:56` | sin comentario |  |

## 4. Valores escritos en código (deberían migrar a catálogo)

| Valor | Literal | Dónde vive | Decisión de Pablo |
|---|---|---|---|
| VENTANA de firma del webhook | `Duration.ofMinutes(5)` | `servicios/aportes/src/main/java/bo/aportaya/aportes/dominio/VerificadorDeFirmaWebhook.java:30` |  |
| VENTANA_EN_DIAS del vencimiento de una obligacion | `30` | `servicios/aportes/src/main/java/bo/aportaya/aportes/dominio/VencimientoDeObligacion.java:41` |  |
| Plazos de investigacion por severidad (dias): CRITICA 5, ALTA 15, MEDIA 30, BAJA 45 | `5/15/30/45` | `servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/ConfiguracionDeCumplimiento.java:69-72` |  |
| Plazos de respuesta por severidad (horas): 24/48/72/120; por omision 72 | `24/48/72/120/72` | `servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/ConfiguracionDeCumplimiento.java:80-84` |  |

## 5. Nuevos del 2026-12-09 (D30/D31)

| Parámetro | Valor | Dónde vive | Procedencia |
|---|---|---|---|
| Máximo de grupos vivos del piloto | 10 | `servicios/grupos/src/main/resources/application.yml` (`aportaya.piloto.max-grupos-vivos`) | Pablo, D31, 2026-12-09 |
| Máximo de personas del piloto | 100 | `servicios/identidad/src/main/resources/application.yml` (`aportaya.piloto.max-personas`) | Pablo, D31, 2026-12-09 |
| Dinero real | apagado (`false`) | `servicios/aportes/src/main/resources/application.yml` (`aportaya.dinero-real.habilitado`) | Pablo, D30, 2026-12-09 |

## 6. Qué NO cubre este inventario

- Timeouts, TTL de tokens y largos máximos de seguridad/UX (no son parámetros financieros); `15-eventos-y-plantillas`, roles y permisos.
- Valores cargados por backoffice en una base viva (este inventario lee el repositorio, no una base desplegada): puede haber versiones de parámetro firmadas que aquí no se ven.
- Variables de entorno definidas en el despliegue (`docker-compose.coolify.yml` y secretos).
- Feriados (`12-calendario-habil.json`): son dataset con procedencia propia, no parámetros.

## Firma

Aprobado por: ____________________ (Pablo) · Fecha: __________ · Confirmación de Cumplimiento: ____________________ · Fecha: __________

