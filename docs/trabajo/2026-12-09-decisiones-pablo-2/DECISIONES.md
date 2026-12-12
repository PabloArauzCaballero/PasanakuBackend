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

## Decisiones del 2026-12-10 (tarde): «lo más recomendado según la ley»

Pablo delegó el criterio («lo más recomendado según la ley», 2026-12-10). Textos consultados ese día. **No es un dictamen:** lo
firma el asesor jurídico antes de operar con dinero real (D32 sigue igual: provisionales del piloto).

| # | Tema | Decisión | Fuente |
|---|---|---|---|
| D33 | Saldo máximo de la billetera | Se mantienen los topes por nivel ya aprobados en D32: SIMPLIFICADA Bs 2.000, ESTANDAR Bs 5.000, AMPLIADA Bs 20.000, REFORZADA Bs 50.000. La recarga que los pasaría se rechaza antes de cobrar (AP-CU10-02). **No se encontró una norma que fije un saldo máximo en Bs**; lo que la norma fija es el tope por OPERACIÓN: 2,5 salarios mínimos nacionales, hoy Bs 8.250 (2,5 × Bs 3.300). Los Bs 7.000 por operación del sistema lo cumplen | RSPIEPCL del BCB (RD 079/2022), art. 21: https://bolivia.infoleyes.com/norma/5614 · SMN 2026: DS 5516, art. 23 (leído en fuentes secundarias; confirmar en la Gaceta). Comparación de mercado, no norma: BNB publica Bs 7.000 y Bs 56.000 según perfil |
| D34 | Destino del recargo por mora | Lo que Pablo ya había decidido en ADR-056 R2: al **fondo del grupo**; si el fondo no alcanzó y alguien esperó, a quien esperó; **nunca** a la empresa. Deja sin efecto la fila D1 de tableros (fondo de garantía de la plataforma) y el supuesto S3 de garantía (pozo). Tope legal: **3 % mensual**, sin capitalizar (se retira `DIARIO_COMPUESTO`), y nunca más que la cuota. La tasa vigente (2 %) lo cumple | Código Civil, arts. 409 (3 % mensual), 410 (todo recargo es interés), 412 (prohíbe capitalizar), 413 (usura), 534 (la pena no supera la obligación): https://faolex.fao.org/docs/pdf/bol198030.pdf |
| D35 | Proveedor de pago de los desembolsos | Transferencia electrónica interbancaria (ACH, cámara de compensación) a la cuenta verificada del beneficiario, ordenada por la **misma entidad financiera que administre el fideicomiso** que respalda el dinero. Ni efectivo ni cuentas de la empresa o del organizador. En TEST: `ACH_INTERBANCARIA` simulado. Qué banco: se define al firmar el contrato; la ley no lo elige | Ley 393, art. 373 (la empresa de pago móvil respalda el dinero electrónico con un fideicomiso administrado por una entidad de intermediación financiera) y art. 371 (no puede hacer intermediación ni terciarizar el servicio), texto leído: https://www.economiayfinanzas.gob.bo/sites/default/files/2021-07/LEY%20393_%20actualizada_el_2019.pdf. RN-18 y regla 91.3.3 del proyecto |
| D36 | Cuentas contables 9.x (sintéticas) | Se **eliminan**, como Pablo ya había decidido en P-04 («eliminar todo»). Cada cuenta lógica pasa a una cuenta que **ya existe** en el plan: fondo 2.1.03, pozo 2.1.02, desembolso 1.1.01 (custodia), moroso 1.2.02 (subrogación del fondo), cobros por liquidar 1.1.02 (bancos recaudadores). «Caja de la empresa» desaparece. En dólares no se mapea nada: se rechaza. En TEST las 9.x no tenían movimientos. Lo confirma Contabilidad antes del dinero real | `sql/60_semillas/01-plan-de-cuentas.sql`; RSPIEPCL: la empresa de pago móvil emite billetera «exclusivamente en moneda nacional» |
| D37 | Tablas del respaldo empresarial en TEST | Se borran (P-04, D5, D13) con respaldo restaurado justo antes; 9 vacías y 1 fila de configuración | Delegación de Pablo, 2026-12-10: «hacé lo más recomendado» |
| D38 | Evidencia de las filas «de dispositivo» | Pablo (2026-12-11): «en emulador se puede también». El emulador de Android y el simulador de iOS valen como evidencia para cerrar esas filas. Cada cierre declara en qué emulador o simulador corrió y qué no ejercita: rostro y cámara reales, un iPhone físico con TestFlight y rendimiento en hardware de gama media. Esos tres puntos quedan en la guía de prueba en teléfono, que corre Pablo | Pablo, 2026-12-11, en la conversación |
| D39 | Código por correo para operadores, solo en TEST | Pablo (2026-12-11): quiere entrar al backoffice de TEST con correo y clave y recibir el segundo factor **por correo**, porque en TEST no hay SMS. **Código por correo para operadores, SOLO en TEST, interruptor apagado por omisión (`aportaya.identidad.operador.factor-por-correo` / `IDENTIDAD_FACTOR_CORREO_OPERADOR`); producción sigue con TOTP (R-SEG-10).** Con perfil productivo el interruptor se ignora aunque esté en true. Supuesto a confirmar con Pablo. | identidad CU04Autenticar / CU04StepUp |

**Abierto:** si una multa fija del 2 % cobrada a los pocos días de vencer se juzga como interés mensual (cumple) o prorrateado por día
(art. 409). Lo responde el asesor jurídico.

**Abierto:** el art. 371.b prohíbe terciarizar el servicio a la empresa de pago móvil; cómo se reparte el rol entre AportaYa y la entidad con
licencia lo define el asesor jurídico antes de producción.
