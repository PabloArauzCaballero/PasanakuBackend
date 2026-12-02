# Inventario y catálogo de brechas — cierre del traspaso y MVP (móvil + portal admin)

- Fecha: 2026-12-01 · Orquestadora: sesión `session_01979NUjuGtxGjtpR6w8PLXu` · Base: `origin/dev` @ `da44e755c`
- Fuentes: `plan_status.py --json` (todos los PLAN.md), sección «A medias»/«Pendiente» de cada REPORTE.md 2026-11-21 → 2026-12-01,
  `docs/trabajo/2026-11-24-gobierno-de-usuarios/TRASPASO.md`, `PENDIENTES.md`, PRs abiertos, mapa del ciclo central (agente de descubrimiento).
- Severidad: **S1** rompe dinero/seguridad o el ciclo central · **S2** el MVP no se puede demostrar · **S3** deuda/documental.
- Dueño: `EJEC` = sesión ejecutora · `PABLO` = decisión o acceso que solo tiene Pablo (`DECISION_REQUIRED` / infraestructura).

## Integración (decidida por el usuario el 2026-12-02: opción b)
Las ramas aprobadas por su revisora se integran en `claude/nice-mayer-29szbv` (la rama de esta orquestación), con la CI corrida sobre el conjunto, y se abre **un solo PR a `dev`**. Nada se mergea a `dev` sin confirmación explícita del usuario.

### Estado de la rama de integración
| Rama | Estado | Pasos de CI sobre el conjunto |
|---|---|---|
| EJEC-8 `98cced6a` (B-15 apertura de periodos 2..N; REV-8 4.ª pasada PASS con observaciones @3cdffe88: R8-20/21/22 abiertas) | integrada sin conflictos | `evidencia/integracion-12-ci-pasos.txt` «FALLOS: ninguno»; `evidencia/integracion-12-esquema-x2.txt` ×2 exit 0, 463 tablas |
| EJEC-7 `6e035c79` (REV-7 4.ª pasada PASS, @1de707bb; R7-18 Baja abierta) | integrada (cifras 201→202 reales por `verificar_seguridad.py`) | `evidencia/integracion-11-ci-pasos.txt` «FALLOS: ninguno»; `evidencia/integracion-11-esquema-x2.txt` ×2 exit 0, 463 tablas |
| EJEC-7 `845f4682` | integrada | `evidencia/integracion-2-ci-pasos.txt`: 15/15 exit 0 |
| EJEC-2 `d62d82335` | integrada | idem |
| EJEC-7 `8f48d8ce` (B-47) | integrada (conflicto de cifras 200/195 → 201 reales) | `evidencia/integracion-10-ci-pasos.txt` 15/15; `evidencia/integracion-10-esquema-x2.txt` |
| EJEC-5 `25559c9e` | integrada | `evidencia/integracion-8-ci-pasos.txt` |
| EJEC-1 `58739ac5` | integrada (conflictos en las fuentes resueltos conservando ambos lados; derivados regenerados) | `evidencia/integracion-7-ci-pasos.txt`: 15/15; `evidencia/integracion-7-esquema-x2.txt`: ×2 exit 0, 463 tablas |
| EJEC-9 `3c74ee5c` (final, aprobada sin observaciones) | integrada | `evidencia/integracion-9-ci-pasos.txt`: 15/15 |
| EJEC-9 `fd5b6edc` | integrada | `evidencia/integracion-6-ci-pasos.txt`: 15/15; `evidencia/integracion-6-esquema-x2.txt`: esquema completo aplicado ×2 en Postgres 16, exit 0, 463 tablas |
| EJEC-4 `1605b427` | integrada | `evidencia/integracion-5-ci-pasos.txt`: 15/15 exit 0 |
| EJEC-6 `e081da10` | integrada | `evidencia/integracion-4-ci-pasos.txt`: 15/15 exit 0 («FALLOS: ninguno») |

## Catálogo

### C1 — Dinero e integridad (regla 91) · backend
| ID | Brecha | Origen | Sev | Dueño |
|---|---|---|---|---|
| B-01 | Reembolso negativo: la base lo rechaza (`ck_reembolso_monto`) pero la API no lo valida ni mapea `23514` → 422 | f1-integridad-mayor H1.S4.M2 | S1 | EJEC |
| B-02 | `clave_idempotencia` falta en `aportes.reembolso`, `garantia.movimiento_fondo`, `garantia.abono_recuperacion`, `nucleo_financiero.retencion_saldo`, `tarifas.devengo`/`devolucion_comision`, `entregas.deduccion_entrega`; la violación de unicidad no se devuelve como respuesta idempotente | f1-integridad-mayor H1.S5.M2 | S1 | EJEC |

| B-09 | **Devolución de comisión sin serializar (CU-33)**: con 8 pedidos concurrentes de Bs 18 sobre un cobro de Bs 18 se devolvieron hasta Bs 144. Preexistente en `dev`. Hallado por REV-1 (R1-01). **Corregido en `ea2be2aa`** (advisory lock en caso de uso y trigger): 1 fila / Bs 18,00; pendiente 2.ª vuelta de REV-1 | REV-1 | S1 | EJEC-1 |

| B-10 | **15 importes más sin moneda** (+5 a confirmar) en contratos de otros servicios: aportes 1, cumplimiento 5, garantía 1, grupos 1, organizador 2, tarifas 5; inversiones +5 por confirmar. Tabla archivo:línea en la rama de EJEC-7, `evidencia/H2-barrido-clasificado.md` | EJEC-7 (barrido) | S1 (regla 91.1.2) | EJEC (próximo lugar libre, por servicio sin pisar a otras sesiones) |
| B-21 | `transaccion_billetera.moneda` sin CHECK de dominio: un valor inválido puede tirar con 500 el listado de reversos (R7-05b) | EJEC-7 | S2 | EJEC (dueño de billetera) |
| B-11 | Catálogo de operaciones desfasado tras el contrato 1.6.0 de nucleo-financiero (`apps/backoffice/.../operaciones.json`, `servicios/auditoria/.../catalogo-operaciones.json`): el paso de CI «catálogo sin divergencia» queda en rojo hasta regenerarlos | EJEC-7 | S2 | EJEC-7 (devuelta por REV-7: R7-01..R7-06, con permiso para regenerar los catálogos derivados) |
| P-18 | Fecha de corte de la convivencia del step-up para operadores (hoy `2026-12-15T00:00:00Z`: sin evidencia pasa con aviso hasta esa fecha); y si la retención debe leerse del mayor de nucleo-financiero (A1 de EJEC-10) | DECISION_REQUIRED | Pablo |
| P-28 | Cargar en Coolify (TEST/prod) las variables obligatorias de corte del step-up (`*_STEP_UP_EXIGIDO_DESDE` de entregas y núcleo, `IDENTIDAD_STEP_UP_V1_HASTA`) ANTES de desplegar: sin ellas los servicios no arrancan (a propósito, regla 90.3.4). Valor = P-18 | operaciones | Pablo |
| P-27 | **Liquidación de tarifas con dos monedas en el mismo mes** (R7-22): hoy, con AP-CU35-06, un mes con dos monedas no se puede liquidar nunca (falla cerrado). ¿Se liquida por separado cada moneda, se convierte con tipo de cambio registrado (¿cuál y de qué fecha?), o se prohíbe operar dos monedas en un mes? | DECISION_REQUIRED | Pablo |
| P-26 | Moneda del **límite del organizador**, moneda del **sandbox regulatorio** y qué hacer con los **reclamos viejos sin moneda** (A-7 de EJEC-7b, `docs/trabajo/2026-12-02-ejec7b-moneda-resto/REPORTE.md`) | DECISION_REQUIRED | Pablo |
| P-25 | **¿Quién verifica la cuenta bancaria del beneficiario (R10-02)?** Hoy la autodeclaración la deja PENDIENTE y no hay verificador ni flujo de soporte: sin verificación nadie puede cobrar. Opciones: operador de backoffice con step-up, micro-depósito, validación por el proveedor de pagos | DECISION_REQUIRED | Pablo |
| P-24 | ¿Se permite reversar un REVERSO (deshacer una reversa)? Hoy se permite y cuadra | negocio | Pablo |
| P-23 | Alerta de la cola muerta de Kafka (umbral, responsable y canal) y disparador del reproceso (endpoint o runbook): hoy hay métrica `aportaya.kafka.cola_muerta{topico}` y reproceso por código, sin alerta configurada | operaciones | Pablo |
| P-22 | **¿Qué pasa con una cuota PAGADA cuyo aporte se reversa (CU-14)?** (1) vuelve a pendiente / EN_MORA, como `CU21CompensarAporte`; (2) estado REVERTIDO sin mora; (3) prohibir CU-14 sobre aportes y usar la devolución CU-19. Hasta decidir, la obligación sigue PAGADO con la plata ya devuelta (estado intermedio declarado); falta el consumidor idempotente en `aportes` | DECISION_REQUIRED | usuario/Pablo |
| P-21 | Reversas ya ejecutadas sin contra-asiento en datos reales (TEST): correr la consulta de detección y el plan de contra-asiento retroactivo de `docs/trabajo/2026-12-01-ejec7-importe-con-moneda/REPORTE.md` y el chequeo de duplicados ANTES de aplicar R-AUD-15 | DECISION_REQUIRED / acceso a TEST | Pablo |
| P-20 | Rastro de lectura del OPERADOR en `GET /entregas*`: `registro_acceso_datos.usuario_afectado` es NOT NULL y `entregas` no conoce participante→usuario. Opciones en `docs/trabajo/2026-12-01-ejec10-entregas-stepup/REPORTE.md` | técnica/cumplimiento | Pablo |
| P-19 | **Organizador y desempate (R11-01):** si nadie tiene historial (grupo nuevo), el desempate por fecha de ingreso y luego por número de cupo hace que **el organizador cobre primero**, porque entra al grupo antes que todos y tiene el cupo 1. Choca con «sin posición especial». Opciones: (a) aceptarlo; (b) desempate entre quienes no tienen historial por sorteo verificable o al azar; (c) el organizador va último entre los empatados | DECISION_REQUIRED | usuario/Pablo |
| P-17 | Orden por calificación — pendientes de EJEC-11: A1 desempate (fecha de ingreso, luego número de cupo); A2 ¿sin permuta/subasta también en los grupos ya sorteados?; A3 el traspaso CU-64 lleva un turno temprano al entrante; A6 la última firma ya no conforma el grupo (solo `/inicio`); A7 grupos CONFORMADO sin sorteo no tienen cómo obtener orden | DECISION_REQUIRED | Pablo |
| P-16 | ¿Se puede abrir el periodo N con cuotas del N-1 impagas? ¿Y en un grupo CONFORMADO (todavía sin turnos)? No hay regla escrita (REV-8, R8-04) | DECISION_REQUIRED | Pablo |
| P-14 | `tg_ddd_pep` exige EXACTAMENTE diligencia REFORZADA a un PEP y rechaza CONTINUA: ¿una diligencia más exigente que REFORZADA debería aceptarse? | cumplimiento | Pablo |
| P-13 | Confirmar el rediseño de `beneficiario_final`: versionar con `sustituido_en` en vez de borrar (B-27); por retención legal no se borra | cumplimiento | Pablo |
| P-12 | **URGENTE: hoy NINGÚN rol puede usar `resolverDescargo` en producción (solo ORGANIZADOR tiene GRUPO_ADMINISTRAR y la RLS no le deja ver el expediente ni el descargo).** ¿Quién resuelve un descargo de incumplimiento (CU-25)? La RLS de `registro_incumplimiento` solo deja verlo a BACKOFFICE/CUMPLIMIENTO/AUDITOR, pero el endpoint pide `GRUPO_ADMINISTRAR`: si lo resuelve un organizador recibe «expediente no existe» (EJ1-N2; regla 91.4 debido proceso, RN-18) | DECISION_REQUIRED | Pablo |
| P-11 | Código de error de titularidad en el contrato de CU-03 (R6-04) | contrato | EJEC (cumplimiento) |
| P-10 | Confirmar el criterio conservador de CU-03: una autodeclaración PEP nunca baja la calificación de riesgo vigente (aplicado por EJEC-6 tras R6-01) | cumplimiento | Pablo |
| P-09 | Backfill de la moneda de los cierres diarios anteriores (hoy null) | decisión | Pablo |

| B-12 | **Hecho por EJEC-10 @ e8fa77bd (R1 separación AP-CU22-04, R2 retención decidida por el servidor, B1–B4 con test rojo→verde), pendiente B-33/B-34/R4-17 y revisión.** **Defectos de `entregas` hallados por EJEC-4 contra el backend real:** R1 CU-28 no impide que quien autorizó emita la orden (separación de funciones, S1; **REV-4 lo reprodujo: misma persona autoriza, sale, vuelve por enlace directo y emite; `CU28EmitirDesembolso.java:85-110` no compara emisor con autorizador**); R2 `saldoRetenido` lo afirma el cliente (S1, regla 90.1.7); B1 periodo sin obligaciones (AP-CU21-05) sale como AP-CU22-06 «aportes no respondió»; B2 `POST /desembolsos` responde 409 `R-DES-01` fuera del contrato y del patrón AP-CU; B3 `historial_estado_entrega` queda vacío. Contexto: `ejecucion`/`respuesta` retiradas (410), no hay `GET /entregas` | EJEC-4 | S1 | EJEC-10 |

| B-14 | **`FOR UPDATE` sobre tablas append-only falla con el rol real** — **corregido en `8f47afcd`** (CU-31 y CU-25; barrido 14→12 candados, 0 sin privilegio), pendiente 2.ª vuelta de REV-1 —: `CU31DevengarComision:161` (`devengos.bloquear`) daría 42501 en producción; los tests no lo ven por correr como superusuario. Hallado por EJEC-1 (EJ1-N1) al corregir B-09, donde se usó `pg_advisory_xact_lock` por la misma razón | EJEC-1 | S1 | EJEC-1 (en su rama, con barrido de los 5 servicios) |

| B-20 | **Hecho por EJEC-10 @ e8fa77bd (step-up en servidor para autorizar entrega, emitir orden y aprobar/rechazar retiro; `GET /entregas/{id}`, `GET /entregas` con bandejas, `GET /billetera/retiros/{id}` enmascarado y auditado; contratos compatibles).** **Contratos de dinero sin step-up ni datos para decidir** (EJEC-4): `EntradaAprobacionRetiro` es un cuerpo cerrado `{desenlace, motivo}` sin `evidenciaMfa`; entregas y desembolsos tampoco exigen step-up (un step-up solo en el cliente sería una barrera falsa, 95.6.1). No hay `GET /billetera/retiros/{id}` y la bandeja no trae cuenta destino, titular ni fecha de cambio de cuenta (91.3.3 enfriamiento). No hay `GET /entregas` con beneficiario, grupo, turno y deducciones (UX-P-06) | EJEC-4 | S1 | EJEC-10 |

| B-36 | **Hecho por EJEC-1 @ 574909b3, pendiente REV-1.** **El imputado no puede ver su propio expediente de incumplimiento** (RLS de `registro_incumplimiento`: PARTICIPANTE=0) → `presentarDescargo` falla en producción: debido proceso roto (91.4) | EJEC-1 (EJ1-N2 ampliado) | S1 | EJEC-1 |
| P-15 | `movimiento_fondo`: el CHECK de clave no se puede validar sobre filas viejas (R-AUD-01 impide el UPDATE): se recomienda dejarlo NOT VALID | decisión | Pablo |
| B-39 | **Hecho por EJEC-1 @ f87d0c42 (`GET /aportes/obligaciones/{id}` y `…/participantes/{id}/obligaciones-abiertas`), pendiente 3.ª vuelta de REV-1; luego la app (EJEC-3) se adapta al contrato real.** **`aportes` no expone la lectura de las obligaciones de una persona** (`GET /aportes/obligaciones/{id}`, obligaciones abiertas del participante): con UX-M-02 corregido (monto ya no sale de la URL), la app real no puede pagar (404 AP-VAL-05) | EJEC-3 | S1 | EJEC-1 (encolada tras B-36) |
| B-40 | `DetalleEnlaceDelGrupo` sin cupos totales, inicio, día de cobro ni organizador (UX-M-13): la persona no tiene datos para decidir unirse | EJEC-3 | S2 | EJEC (grupos, con B-19) |
| B-45 | **Corregido por EJEC-1 @ 58739ac5 (RLS + R-GAR-16; auto-aceptación 0 filas), pendiente 4.ª pasada REV-1.** **`descargo_participante` (y su historial/evidencia) sin RLS: el imputado puede cambiar su propio descargo a ACEPTADO y leer los descargos de todos** (REV-1, R3-03; preexistente) | REV-1 | S1 | EJEC-1 |
| B-46 | **Corregido por EJEC-1 @ 58739ac5 (listado estricto: todo ajeno → 404); queda R3-02b en el estado de CU-21 como DECISION_REQUIRED.** Oráculo de existencia en `aportes`: `participanteEsDelUsuario` con `orElse(true)` distingue participante ajeno con o sin obligaciones (R3-02) | REV-1 | S2 | EJEC-1 |
| B-49 | El trigger de R-GAR-16 solo frena si su dueño saltea la RLS; con un dueño sin BYPASSRLS el UPDATE pasa, y el repo no fija el OWNER de las funciones/triggers (REV-1, R4-01) | REV-1 | S2 | EJEC (esquema) |
| B-22 | ERP: `CobranzasRepositorio:63` y `ComprasRepositorio:181` hacen `FOR UPDATE` sin privilegio → 42501 con `svc_erp` (REV-1, 2.ª vuelta) | REV-1 | S2 | EJEC (ERP, próximo lugar) |
| B-23 | **Corregido por EJEC-1 @ 8b7fe366 (notas=1 con RESPONSABLE_RIESGOS; sin factura → AP-CU33-03 sin escribir), pendiente 3.ª vuelta de REV-1.** **CU-33 devuelve la comisión SIN nota de crédito** si el rol no es BACKOFFICE/CUMPLIMIENTO/AUDITOR (la RLS oculta la factura y el CU sigue); el único rol con `REVERSO_AUTORIZAR` en semillas es RESPONSABLE_RIESGOS → notas=0 | REV-1 | S1 (fiscal) | EJEC-1 (devuelta) |

**Rama `claude/mvp-ejec1-dinero-idempotencia` @ 8f47afcd APROBADA por REV-1 (2.ª vuelta, con observaciones): B-01, B-02, B-09 y B-14 cerradas; B-23 en curso en la misma rama.**

| B-30 | **Corregido por EJEC-6 @ bea1352d (instante tomado después del candado), pendiente de REV-6.** Carrera CU-02 × CU-03: `ahora` tomado antes del candado → la declaración PEP se pierde con 500 en 11/20 corridas (REV-6, R6-12) | REV-6 | S2 | EJEC-6 (devuelta) |
| B-31 | Semillas: el hash de documento se genera sin pimienta → ninguna persona sembrada pasa la titularidad de cuenta bancaria (CU-18) | EJEC-3 | S2 | EJEC (semillas) |
| B-32 | CORS local no admite la cabecera `Idempotency-Key` (la app web no puede mandarla) | EJEC-3 | S2 | EJEC (gateway/NGINX) |
| B-33 | `entregas` escribe `entidadFinanciera` en el MDC (`usr=`): dato financiero en logs (90.2.1) | EJEC-3 | S1 | EJEC-10 |
| B-34 | **Hecho por EJEC-10 @ 66a6bcc7 (`GET /entregas/mi-cobro`, entregas 2.4.0), pendiente REV-10.** Falta la lectura del beneficiario de su propia entrega (`GET /entregas/mi-cobro` → 404); la app no puede mostrar «Cobrar mi turno» real | EJEC-3 | S1 | EJEC-10 |
| B-35 | El tópico de revocación no está en `listar_topicos.py` | EJEC-3 | S3 | EJEC (plataforma) |
| B-62 | REV-10 4.ª pasada FAIL: **R10-21 (Alta) anular con evidencia v2 real da 500** (CHECK de acto); R10-22 identidad v2 no conoce ANULAR_DESEMBOLSO (→ EJEC-13); R10-23 anular una orden ya enviada permite doble pago si el proveedor paga tarde | REV-10 | S1 | EJEC-10 / EJEC-13 |
| B-61 | REV-8 4.ª pasada: R8-21 (Media) una llamada HTTP por periodo ABIERTO cada hora sin cota; R8-20 (Baja) reconciliación toma generadas>0 como cubierto (1 de 6 cuotas pasa); R8-22 (Baja) chequeo de reversa del guion débil | REV-8 | S2 | EJEC-8 |
| B-60 | Hallados por EJEC-7b fuera de alcance: test dependiente del orden en `CU52BandejaTest` (FixturaDeUif borra `acta_comite`, append-only); NPE al reintentar `evaluarDesempeno`; BOB fijo previo en inversiones | EJEC-7b | S2 | sin asignar |
| B-59 | **El portal admin debe migrar a step-up v2** (gobierno de identidad: 19 actos con su acto y recurso; entregas/núcleo con atadura a monto) antes de la fecha de corte de v1 (P-18); hoy el backoffice aprueba retiros sin evidenciaMfa (R10-16) | EJEC-13 / REV-10 | S1 | portal (sesión nueva tras integrar EJEC-10/13) |
| B-58 | Avisos del ciclo (B-42) **apagados por omisión** hasta que `aportes` publique `grupoNombre`/`periodoNumero` en `aporte_cobrado` (D-1 de EJEC-12, R12-09); y D-5: grupos/aportes/entregas deben publicar el usuario destinatario. Sin esto la app no avisa nada del ciclo | EJEC-12 | S2 | aportes (tras integrar EJEC-8) |
| B-57 | (R10-15: EJEC-13 @50cb13bb, en REV-13) REV-10 2.ª pasada FAIL condicionado: **R10-14 (Alta) cuentas autodeclaradas antes del fix siguen VERIFICADA y pagan**; R10-16 corte step-up fijo en código (caída programada el 15-12); R10-17 función en esquema `aportes`; R10-15 identidad acepta evidencia sin acto (→ EJEC-13) | REV-10 | S1 | EJEC-10 / EJEC-13 |
| B-56 | (2) step-up v2 hecho por EJEC-13 @50cb13bb, en revisión REV-13. EJEC-10 @ced6d9ea deja el camino del dinero **cerrado (falla cerrado)** hasta: (1) `grupos` emita `titularUsuarioId` en turnos-asignados v2; (2) `identidad` emita step-up v2 (aud+acto+recurso+monto); (3) P-25 | EJEC-10 | S1 | grupos (tras EJEC-11) / identidad / Pablo |
| B-55 | (R8-18/R8-19 CERRADOS, integrado) R8-18 (Media): aviso de apertura expirado en Kafka deja el periodo ABIERTO sin cuotas para siempre y la reconciliación informa OK; R8-19 (Baja) error de base contado como rechazado. EJEC-8 @f9ac75db PASS con observaciones en REV-8 3.ª pasada; integración pendiente de resolver conflicto con el recorrido de EJEC-5 | REV-8 | S2 | EJEC-8 |
| B-54 | R7-18 (Baja): al adoptar un contra-asiento existente no se verifica que sea el inverso exacto (solo alcanzable escribiendo la base por fuera de CU-24) | REV-7 | S3 | EJEC-7 |
| B-53 | (EJEC-12 @f5a42e159 corrige, REV-12 2.ª pasada en curso) **Las colas muertas (`<tópico>.DLT`) no existen en TEST/CI/ensayo (auto-create apagado): un fallo no reintentable detiene todo el tópico** (REV-12, R12-01); reproceso en bucle (R12-12); traza sin validar por Kafka (R12-03); RECARGO_MORA avisado como aporte (R12-04) | REV-12 | S1 | EJEC-12 |
| B-52 | Los eventos de grupo iniciado, cuota/recordatorio y entrega no traen al USUARIO destinatario (`participanteId` no es usuario), así que no se pueden notificar; `aportes` no publica grupo ni periodo («(sin dato)» en el aviso). Criterio técnico propuesto: agregar `usuarioId` (y grupo/periodo) de forma ADITIVA en el payload del productor (98.1.3), no consultas HTTP por mensaje | EJEC-12 | S1 | EJEC (productores grupos/aportes/entregas, cuando se liberen esas ramas) |
| B-42 | **Hecho en parte por EJEC-12 @ 250eada37 (aporte acreditado de punta a punta, confirmado con aporte_aplicado); el resto bloqueado por B-52. B-28, B-13 y B-41 hechos. Pendiente REV-12.** **En curso: EJEC-12 (con B-28 plataforma Kafka, B-13 cola muerta, B-41).** **Nada encola notificaciones**: `ponerEnCola` no tiene llamador en `src/main` (EJEC-9). Aunque el despacho ya funciona, ningún evento del ciclo genera notificaciones reales (avisos de cuota, entrega, etc.) | EJEC-9 | S1 | EJEC (notificaciones, próximo lugar) |
| B-43 | **`Traza.normalizar` corregido por EJEC-12 @ 6b9ab449b (10/10).** **NGINX corregido por EJEC-5 @ 25559c9e (solo UUID/32 hex; id inválido → 202, sin reflejo); falta `Traza.normalizar` (EJEC-12).** **`X-Request-Id` de cliente sin validar → 500** (`UUID.fromString` en 8 rutas): regresión del arreglo de NGINX (REV-5, R5-12) | REV-5 | S1 | EJEC-5 (NGINX) + EJEC-12 (`Traza.normalizar`) |
| B-44 | Con `transparencia` caída: `POST /grupos` → 422 AP-DOM-01 y verificación pública → 500 con cuerpo por defecto de Spring (sin degradación declarada, 98.2.4) | REV-5 | S2 | EJEC-11 (dependencia nueva grupos→transparencia) |
| B-41 | Logs de plataforma con `%n` literal (R8-09, preexistente) | REV-8 | S3 | EJEC (plataforma) |
| B-48 | **CONFIRMADO por REV-10 (R10-02): sí, DECLARACION_TITULAR → VERIFICADA con texto libre.** ¿El backend acepta una auto-declaración del titular (DECLARACION_TITULAR) como verificación de la cuenta destino del desembolso? Si sí, viola 91.3.3 (cuenta verificada) — verificar en CU-18 (REV-3, R3-04) | REV-3 | S1 si se confirma | EJEC (entregas/billetera) tras evidencia de EJEC-3 |
| B-24 | **Corregido por EJEC-9 @ 86e6e903 (reserva corta, envío fuera de la base con clave, cola muerta al tope); B-25 conectado a un trabajo programado; pendiente 2.ª vuelta de REV-9.** **Confirmado por REV-9 (R9-02): el bucle de `cola_envio` sigue con el GRANT (un ítem que falla deshace el lote y reenvía lo ya aceptado; el veneno nunca llega a cola muerta). Asignado a EJEC-9.** `CU83DespacharLote:103-104` llama al proveedor de notificaciones DENTRO de la transacción (viola 96.3.4): si el commit falla, el mensaje se reenvía (demostrado: 2 envíos) | EJEC-9 | S2 | EJEC (notificaciones) |
| B-25 | `CU83…ejecutar()` (despacho de la cola) no tiene ningún llamador en `src/main`: verificar si el despacho de notificaciones está programado en algún lado o nunca corre | EJEC-9 | S1 si no corre | EJEC (notificaciones) |
| B-37 | El puntaje de reputación (`puntaje_reputacion`, `componente_score`) se BORRA al recalcular, contra CU-71 que exige historizar (cerrar vigencia); ahora es evidencia del orden de cobro (REV-9, R9-01) | REV-9 | S1 | EJEC-9 |
| B-38 | `snapshot_reputacion` modificable por sistema/BACKOFFICE (UPDATE) (R9-04, preexistente) | REV-9 | S2 | EJEC-9 |
| B-26 | `integrationTest` no declara `sql/` como entrada de Gradle: con solo cambios de esquema reutiliza resultados viejos (falso verde en CI) | EJEC-9 | S2 | EJEC (build) |
| B-27 | **Hecho en `claude/mvp-ejec6-rls-otros-servicios` @ 2c178c93; REV-6 (5.ª pasada) lo aprueba en esquema y autorización; queda R6-13 (`now()` de inicio de transacción → 4/20 declaraciones perdidas en carrera) devuelto a EJEC-6.** `CU03DeclararPep:113` borra `beneficiario_final` siempre que hay filas: con el rol real falla toda RE-declaración (no hay DELETE, y no debe haberlo: R-AUD-08, Ley 393, retención 10 años). Rediseño propuesto: `sustituido_en` + UPDATE (versionado), nunca borrar | EJEC-9 | S1 (cumplimiento) | EJEC-6 (asignada; confirmación P-13 de Pablo) |

| B-47 | **APROBADO por REV-7 e integrado (núcleo coherente); la obligación PAGADO espera P-22.** **Contra-asiento corregido por EJEC-7 @ 1014c647 (CU-14 llama a CU-24.reversar en la misma tx; R-AUD-15 reversa única; 5/5 con rol real; cuadre billetera = mayor). Falta la parte de las obligaciones PAGADO (R5-17) y la revisión.** **(REV-5 R5-17: tres fuentes divergen — billetera devuelve, mayor sigue en 300, 6 obligaciones siguen PAGADO; pasado a EJEC-7)** **Reversa EJECUTADA sin contra-asiento en el mayor**: `CU14ReversarTransaccion` mueve la billetera pero no escribe asiento → billetera y mayor descuadrados (91.1.3, 91.1.5). Hallado por EJEC-5 en el recorrido real (B7) | EJEC-5 | S1 (dinero) | EJEC-7 |

| B-50 | **La orden de desembolso acepta CUALQUIER cuenta verificada como destino, no la del beneficiario**: el emisor puede mandarse el pozo a su propia cuenta (reproducido con rol real, ENVIADA_A_PROVEEDOR). `CondicionesDeEmision.java:64`, trigger `fn_des_validar_cuenta_destino` (REV-10, R10-01; preexistente) | REV-10 | **S1 — bloqueante de dinero** | EJEC-10 |
| B-51 | La evidencia de step-up no está atada al recurso, al monto ni al servicio: 1 MFA sirve para hasta 3 actos (R10-03) | REV-10 | S1 | EJEC-10 |

### C2 — Seguridad / RLS · backend

**Rama `claude/mvp-ejec2-seguridad-rls` @ 9cc186fc APROBADA por REV-2 (2.ª vuelta, con observaciones; las Altas abiertas R2-02/R2-03 son B-08, en EJEC-9). B-06 funciona aislado; su envío de punta a punta depende de B-08 (`cola_envio`).**
| ID | Brecha | Origen | Sev | Dueño |
|---|---|---|---|---|
| B-03 | `RecuperacionesDeAcceso.aprobar` consume la evidencia de step-up antes de fijar el contexto de sesión (mismo defecto que #555/#556) | gu-f4 H3.M4, gu-f5 | S1 | EJEC |
| B-04 | Las pruebas de integración corren como superusuario: otros caminos con RLS pueden repetir el defecto; falta barrido con el rol real `svc_*` | TRASPASO 2026-12-01 | S1 | EJEC |
| B-04b | **APROBADO por REV-6 (3.ª pasada; rama `claude/mvp-ejec6-rls-otros-servicios` @ 81660253; Bajas R6-10/R6-11 en curso, R6-02/04/07 esperan decisión)**. Mismo barrido de RLS con rol real en `grupos`, `organizador`, `cumplimiento`, `transparencia` (servicios del ciclo que nadie más toca) | ampliación 2026-12-01 | S1 | EJEC-6 |
| B-13 | **Ahora con impacto demostrado (REV-8, R8-13): un fallo transitorio del consumidor de `periodo_abierto` pierde el evento y el periodo queda sin cuotas para siempre. EJEC-12 (DLT) + EJEC-8 (reconciliación).** El `DefaultErrorHandler` de la plataforma corta los reintentos de Kafka a los 10 s y descarta el mensaje sin cola muerta (REV-2, R2-04) | REV-2 | S2 | EJEC (toca `plataforma/`) |
| B-08 | **GRANT de DELETE faltante** en tablas que el código borra legítimamente (no append-only): `identidad.rol_permiso` (CU-135 editar), `transparencia.componente_score` (CU-71 recalcular), `cumplimiento.beneficiario_final` (CU-03 re-declarar), y 5 casos más en notificaciones/cumplimiento/transparencia reproducidos por EJEC-2. Hoy fallan con 42501 con el rol real. **Agravante (REV-2, R2-02): CU-83 hace DELETE en `notificaciones.cola_envio` sin GRANT; el proveedor envía antes del DELETE, la transacción se deshace y el mensaje se reenvía sin fin.** Corrección en la fuente única (`scripts/generar_ddl.py` → `sql/`), nunca a mano; o rediseño a vigencia si la tabla debe ser inmutable | EJEC-2 H2.S1.M10, EJEC-6 | S1 | EJEC-9; el criterio «borrar vs. vigencia» por tabla es técnico salvo que la tabla sea de auditoría |
| B-05 | `PUT /usuarios-internos/{id}/roles` deprecado sin step-up sigue expuesto. **Reabierta por REV-2 (R2-01, Alta):** nadie lo llama, pero un token robado sí; se exige step-up | gu-b Pendiente, REV-2 | S1 | EJEC-2 (devuelta) |
| B-06 | Consumidor de `identidad.aviso_de_acceso_solicitado` en `notificaciones` (evento `ACCESO_DE_OPERADOR_CAMBIADO` + plantilla) | gu-b Pendiente | S3 | EJEC |
| B-07 | Flujo alternativo y gherkin de `AP-CU08-12` (FILTRO_DE_LISTADO_INVALIDO) en CU-08 | gu-b Pendiente | S3 | EJEC |

### C3 — Ciclo central del MVP (móvil + portal admin) — ver sección «Mapa del ciclo»
| ID | Brecha | Origen | Sev | Dueño |
|---|---|---|---|---|
| M-01 | **Entrega del pozo sin interfaz**: la app no tiene «Cobrar mi turno» ni llama a `/entregas` ni a `/cuentas-bancarias` (CU-18/CU-22); `integration_test/entrega_test.dart` busca textos que no existen | mapa del ciclo | S1 | EJEC-3 |
| M-02 | **Portal admin sin acción de entrega**: no hay pantalla para liquidar/autorizar/ejecutar entrega ni emitir desembolso (`/operacion/desembolsos` es solo lectura) | mapa del ciclo | S1 | EJEC-4 |
| M-03 | No hay recorrido de punta a punta del ciclo completo contra backend real (el recorrido Postman cubre 8 pasos sin aporte ni entrega; `e2eTest` solo outbox) | mapa del ciclo | S2 | EJEC-5 |
| M-04 | Pantalla «esperando la primera cuota» y botón de sorteo bloqueado (H3.S2.M1 de `2026-10-30-arenas-e-inicio-75`) | mapa del ciclo | S2 | EJEC-3 |
| M-05 | Cuentas ya activas sin rol `PARTICIPANTE` → 403 `AP-SEG-01` en billetera; sin backfill | PROGRESO.md | S2 | EJEC-2 (anotar) / PABLO (datos de TEST) |
| M-06 | El aporte por QR es síncrono y el simulador no cubre el aporte; verificar que la semilla dev deja QR_INTEROP activo (#549) | mapa del ciclo | S2 | EJEC-3 (verificar en stack local) |
| M-07 | Repo `PasanakuFrontend` desfasado respecto del monorepo canónico `PasanakuBackend` (sin `docs/trabajo/2026-11-*`) | mapa del ciclo | S3 | PABLO (decidir sincronización del espejo) |

### C3a — Resultado del recorrido de punta a punta real (EJEC-5, `claude/mvp-ejec5-punta-a-punta` @ b39404f5)
Stack real completo (NGINX→gateway→16 servicios→Postgres/Kafka), un comando: `bash despliegue/ensayos/ciclo_central_stack.sh` + `python3 scripts/ciclo_central_recorrido.py`.
| Paso | Resultado |
|---|---|
| P1 alta + KYC | PASS real |
| P2 organizador + crear grupo | PASS real |
| P3 unirse ≥75 % | PASS real |
| P4a inicio | PASS real |
| **P5 apertura de periodo** | ~~FAIL real — corte del ciclo~~ **Corregido por REV-5 (R5-01): el periodo 1 SÍ se paga en real (cuota creada por `grupo_iniciado`, periodo PROGRAMADO admite pago; 3/3 PAGADO, Σ300=300). B-15 aplica a los periodos 2..N** |
| P5 aportes ×3, duplicado, asientos Σ300=Σ300 | PASS contra doble |
| P4b sorteo / verificación pública | PASS / FAIL (B-16; el sorteo se elimina por R-01) |
| P6 cuenta + pozo + 4 ojos + orden de desembolso | PASS contra doble de tiempo; acreditación BLOCKED por diseño (sin webhook del proveedor) |
| Cuadre del mayor | PASS (0 descuadrados; mayor 300 = pozo 300) |

| ID | Brecha | Origen | Sev | Dueño |
|---|---|---|---|---|
| B-15 | **Aprobado por REV-8 con observaciones (R8-01: falta generar las cuotas 2..N automáticamente al abrir el periodo, por evento; devuelto a EJEC-8).** **Corregido por EJEC-8 en `claude/mvp-ejec8-apertura-periodo` @ 54cfb980 (causa: nadie implementaba `Periodo.abrir()`; periodo 1 al iniciar + trabajo diario; recorrido real con periodo 2 pagado y cuadrado), pendiente de REV-8.** **Ningún periodo pasa a ABIERTO** → generar obligaciones 422 `AP-CU21-04`. Alcance corregido por REV-5: el periodo 1 funciona; **los periodos 2..N no se pueden pagar** (el grupo muere después de la primera ronda) | EJEC-5 B1, REV-5 R5-01 | S1 | EJEC-8 (reenfocada) |
| B-28 | **NGINX corregido por EJEC-5 (b67755c1): el id llega a aportes y al trace_id de Kafka. Falta: el consumidor de nucleo-financiero registra «sin-traza» (hipótesis: `InterceptorDeTrazaKafka` no conectado a la fábrica de listeners, `plataforma/`).** Sin correlationId de punta a punta: NGINX pisa `X-Request-Id` (`aportaya.conf:69`), la traza no cruza a grupos ni nucleo-financiero, Kafka «sin-traza» (98.5) | REV-5 R5-03 | S2 | EJEC-5 (NGINX) + EJEC (plataforma, Kafka) |
| B-29 | `Consultas.java:213` sin `@Transactional` (causa de B-16, paquete del sorteo) | REV-5 | S3 (el sorteo se reemplaza) | con R-01 |
| B-16 | `GET /grupos/sorteos/{id}/paquete` → 422 `AP-DOM-01` con mensaje interno filtrado; CU-61 verifica=false | EJEC-5 B2 | S2 (el sorteo se reemplaza; el filtrado de mensaje interno sí importa) | con R-01 |
| B-17 | Los TOTP sembrados de los operadores (incl. `+59171000091`) son marcadores: ningún operador sembrado puede iniciar sesión | EJEC-5 O2 | S2 | EJEC (semillas) |
| B-18 | Mojibake en el mensaje de `R-DES-01` | EJEC-5 B4 | S3 | con B-12 |
| A-02 | `/pagos` solo acepta BILLETERA_MOVIL (QR → AP-CU21-10); la orden QR la abre el cobro. ¿`/pagos` o `/pago-con-saldo` para la app? | EJEC-5 A4 | DECISION | Pablo |

### C3b — Regla de negocio nueva: orden de cobro por calificación (decidida por el usuario el 2026-12-01)
Decisiones confirmadas por el usuario en esta sesión (2026-12-01, respuestas a preguntas cerradas):
1. **Fuente:** puntaje **interno** de Pasanaku (reputación por historial de pagos en la plataforma: `modelo_scoring`, `puntaje_reputacion`). Sin buró externo.
2. **Dirección:** **mejor puntaje cobra primero**; menor puntaje cobra al final.
3. **Momento:** el orden se **calcula y congela al iniciar el grupo** (foto del puntaje de cada uno); empates por **fecha de ingreso al grupo**.
4. **Sorteo:** se **elimina** del producto; quien **no tiene historial va al final** (entre ellos, por fecha de ingreso — supuesto, confirmar).
5. **Privacidad:** todos ven el orden y que el criterio fue la calificación; cada uno ve **solo su propio puntaje** y los factores que lo explican (no se expone el puntaje ajeno; regla 90.2.8).
6. **Cambios de turno:** el orden es **inamovible** después de iniciar el grupo: sin permutas ni subastas.
7. **Organizador:** **sin posición especial**; se ordena por su puntaje como cualquier participante (RN-18).
8. **Grupos existentes:** los ya sorteados **conservan su orden**; la regla nueva aplica a los grupos que se inicien desde ahora.
(5–8 confirmadas por el usuario el 2026-12-02 con «1a, 2a, 3a, 4a».)
Supuesto aún sin confirmar: entre quienes no tienen historial, el orden es por fecha de ingreso al grupo.

| ID | Brecha | Origen | Sev | Dueño |
|---|---|---|---|---|
| R-01 | **APROBADO en lo técnico por REV-11 (3.ª pasada, @ 182ac0df); detalles R11-14/15 en curso; R11-01 (P-19) y R11-05 (P-17) esperan decisión.** Hecho por EJEC-11 @ ec2f89be (ADR-059, CU-137; orden fijado en `/inicio`; foto en `calificacion_turno`; 410 para sorteo/permuta/subasta), pendiente REV-11.** Reemplazar CU-60 (sorteo commit-reveal) por «asignar orden por calificación» al iniciar el grupo: caso de uso nuevo o reescritura de CU-60, `turno.criterio_asignacion` = reputación, foto inmutable del puntaje usado (equivalente a `snapshot_sorteo`), verificabilidad para el participante | decisión 2026-12-01 | S1 | EJEC (cuando se libere lugar; toca `grupos` y `transparencia`, hoy de EJEC-6) |
| R-02 | **App: en curso (EJEC-3, tras REV-3). Portal: pendiente.** Retirar el sorteo de app y portal y mostrar el criterio del orden. Inventario de la app (REV-UX-1, rama `claude/mvp-revux1-movil` @ 9a5ccf53, «Aviso posterior»): rutas `/pasanaku/grupos/:id/sorteo`, `/pasanaku/sorteos/:id/verificar`, `/pasanaku/sorteos/:id/turno`; pantallas de sorteo, ruleta y verificación; opción «Sorteo al azar» al crear grupo; dominio `cu60_sortear_turnos`, `cu61_verificar_sorteo`; ~25 textos; contrato `grupos.yaml` `SorteoDelDetalle`, `puedeSortear`, `modalidadTurnos` | decisión 2026-12-01 | S1 | EJEC-3 / EJEC-4 tras R-01 |
| R-03 | Documentación: CU-60/CU-61, `docs/entidades/02_grupos_turnos.md`, ADR de la decisión, flujos funcionales | decisión 2026-12-01 | S2 | EJEC (con R-01) |

### C3c — Hallazgos de la revisión UX del portal (REV-UX-2, 34: 2 Bloq · 8 Alta · 15 Media · 9 Baja)
Informe: rama `claude/mvp-revux2-portal`, `docs/trabajo/2026-12-01-revux2-portal/INFORME-UX.md` (contra mock Prism, sin stack real).
| ID | Brecha | Sev | Dueño |
|---|---|---|---|
| UX-P-01 | Retiro autorizado sin ver solicitante/cuenta/enfriamiento/2FA, monto desde el state de navegación, sin confirmación ni step-up | Bloq (S1) | EJEC-4 |
| UX-P-02 | Cierres diarios: importe sin moneda en `nucleo-financiero.yaml` (viola 91.1.2). **APROBADO por REV-7 (2.ª vuelta, 0 Bloq/Alta/Media): rama `claude/mvp-ejec7-importe-con-moneda` @ 845f4682 lista para integrar** | Bloq (S1) | EJEC-7 |
| UX-P-03..10 | Tablero sin pendientes reales, personas como UUID, detalle de admisión/grupo sin datos, custodia con doble juicio de cuadre, UUID en texto libre, pestañas cortadas en 390 | Alta | EJEC-4 (después de M-02/A-01) |
| UX-P-11..34 | Media/Baja | Media/Baja | EJEC-4 las registra si no llega |

### C3d — Hallazgos de la revisión UX de la app (REV-UX-1, 26: 3 Bloq · 10 Alta · 9 Media · 4 Baja)
Informe: rama `claude/mvp-revux1-movil` @ 992289ff, `docs/trabajo/2026-12-01-revux1-movil/INFORME-UX.md` (Flutter web contra mock + doble sintético).
| ID | Brecha | Sev | Dueño |
|---|---|---|---|
| UX-M-01 | Ningún camino de UI a «aportar»: el ciclo no se puede recorrer en la app | Bloq (S1) | EJEC-3 |
| UX-M-02 | Aportar toma el monto de la URL (`?monto`, default 0,00) en vez de la obligación del backend | Bloq (S1, dinero) | EJEC-3 |
| UX-M-03 | Crear grupo fija en silencio cupos, día de cobro e inicio | Bloq | EJEC-3 |
| UX-M-05..13 | Errores 422 genéricos, campo sin nombre accesible, contraste de chips, modo oscuro, «al día» con deuda, CTAs, textos | Alta | EJEC-3 |
| B-19 | (cola: junto con B-40, sesión de `grupos` cuando EJEC-11 termine) `DetalleDelGrupo` no trae próximo vencimiento, fecha/monto de mi turno ni pozo (UX-M-04): ampliar el contrato de `grupos` | Alta | EJEC (backend `grupos`) |

### C4 — Móvil
| ID | Brecha | Origen | Sev | Dueño |
|---|---|---|---|---|
| F-01 | Matriz de capturas de grupos/detalle (3 anchos × 2 temas × datos/cargando/error) | gu-h H1.S4.M1, PENDIENTES H8.S4.M4/H10.S3.M1 | S2 | EJEC |
| F-02 | Verificar que `assembleRelease` sin secretos falla con el mensaje y `--debug` no cambia | gu-h H1.S1.M1 | S2 | EJEC (requiere Android SDK) |
| F-03 | Recorridos AVD de sesión (H10.S2.M2–M6) contra backend | PENDIENTES | S2 | EJEC (web/AVD) |

### C5 — Portal admin (backoffice)
| ID | Brecha | Origen | Sev | Dueño |
|---|---|---|---|---|
| A-01 | Invitación de operador: errores por campo, paso del QR TOTP y estado de carga sin capturar | gu-c H6.S1.M2 | S2 | EJEC |

### C6 — Conciliación documental (reportes desactualizados)
| ID | Brecha | Origen | Sev | Dueño |
|---|---|---|---|---|
| D-01 | **Conciliado** (ver `evidencia/plan-status-conciliacion.txt`). Reportes con «A medias esperando CI» cuyos PR ya se mergearon con CI verde: contrato-caso-y-parametros H1.S2.M2, nombre-operador H1.S1.M3, gu-c (4/23), gu-f (0/13 en plan, 11/13 en reporte), gu-g H2.S1.M3, gu-f4 H3.M4/H3.M8, qr-interop H1.M5, regenerar-catalogo H1.M3, ci-catalogo H1.M4 | plan_status + REPORTEs | S3 | EJEC |
| D-02 | 12 PLAN.md malformados (IDs `H1.M1` o sin microtareas) que `plan_status.py` no cuenta. **Conciliado:** 7 renombrados + 1 duplicado (gu-a). **Quedan 7 sin tabla de microtareas** (`2026-11-21-plan-correcciones`, `tanda2-l1`, `tanda2-l2`, `tanda2-l3l5`, `tanda2-l4l6`, `2026-11-25-revocacion-kafka`, `2026-11-26-gu-f2`): reescribirlos inventaría microtareas a posteriori; se dejan como deuda declarada | plan_status | S3 | orquestadora |
| D-03 | `PENDIENTES.md` desactualizado (2026-10-14) | PENDIENTES.md | S3 | EJEC |
| D-04 | `TRASPASO.md` del 26-11 al 01-12 solo en la rama `claude/modest-newton-4ckcid` | git | S3 | EJEC |

### C7 — Solo Pablo (no se ejecuta: se deja registrado con su contrato simulado cuando aplica)
| ID | Pendiente | Tipo |
|---|---|---|
| P-01 | Informe del agente del VPS; correr `despliegue/ensayos/proveedor_qr_test.sh` en TEST (segunda corrida `cambios: 0`) | acceso a TEST |
| P-02 | TOTP del operador, dispositivo real, keystore de Android | credenciales/hardware |
| P-03 | Dependabot #552, #553, #554, #560 (backend) y #60–#63 (frontend) | decisión |
| P-04 | Proveedor de pasarela real (P-15); cadena `orden_cobro → intento_pago` en CU21 | DECISION_REQUIRED |
| P-05 | Fecha real de operadores dados de alta con `1990-01-01` (A8); bitácora de la corrección | DECISION_REQUIRED |
| P-06 | `GET /sesion/validez/{id}` además del fallo cerrado; gateway consume revocación (ADR-030 §3/§5) | DECISION_REQUIRED |
| P-07 | Promoción #561 dev → test (CI verde, esperando merge) | decisión |
| P-08 | Pruebas con rostros reales (H6.S2.M3), goldens canónicos en macOS (H10.S1.M6/M7) | personas/hardware |

## Mapa del ciclo (resumen del descubrimiento, peldaño DISCOVERED)
1. Alta/KYC: `identidad` CU-01/02/04; app `/registro*`, `/ingreso`; portal `/cumplimiento/verificaciones` (aprobación manual → rol PARTICIPANTE).
2. Grupo: `organizador` CU-90/91 + `grupos` CU-20 `POST /grupos`; lo crea el organizador en la app (`/pasanaku/grupos/nuevo`); portal `/postulaciones-organizador`.
3. Unirse: `grupos` CU-68/69; app `/pasanaku/unirse-a-un-grupo`, `/g/:codigo`; portal `/admisiones`.
4. Inicio y sorteo: `POST /grupos/{id}/inicio` (≥75 % cupos), CU-60 compromiso+revelación; app `/pasanaku/grupos/:id/sorteo`; portal `/grupos` (lectura).
5. Aporte QR: `aportes` CU-21 `POST /aportes/obligaciones/{id}/pagos` (Idempotency-Key, síncrono), webhook CU-100 solo concilia; mayor en `nucleo-financiero` CU-24 por Kafka; app `/pasanaku/obligaciones/:id/aportar`; portal `/operacion/custodia`, `/operacion/cierres-diarios`.
6. Entrega: `entregas` CU-22 `POST /entregas/pozo-completo` → autorización → ejecución → `POST /desembolsos` (CU-28); cuenta bancaria CU-18. **Sin interfaz** (M-01, M-02).
- Stack local: `docker compose -f despliegue/compose/base.yml --profile base up -d --wait`, `scripts/generar_compose.py`, `despliegue/ensayos/arranque_completo.sh`; semillas `scripts/generar_semillas.py` + `sql/aplicar.sql`; grupo `GRP-DEMO-01`; app con `--dart-define=API=http://localhost/api/v1`; portal `yarn workspace @aportaya/backoffice start:stack`.
