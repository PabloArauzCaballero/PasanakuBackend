# Plan — Correcciones abiertas de hitos impares (rama dec5-correcciones-impares)

- Fecha: 2026-12-10 · Repo: monorepo · Predecesores: `2026-11-21-plan-correcciones`, `2026-12-09-dec4-correcciones`, `2026-12-09-dec3-*`
- Resultado observable: cada fila abierta de H1/H3/H5 del plan de correcciones queda HECHO con salida literal, o con su estado real (A MEDIAS con las cuatro respuestas / BLOQUEADO con simulación de tres niveles, regla 65).
- Kill-test: `grep -c "| TODO |"` de las filas H3 del plan origen no baja y las pruebas dirigidas no existen.

## Alcance
- IN: filas TODO / A MEDIAS / BLOQUEADO de H1, H3 y H5 del plan de origen, salvo las dos de abajo.
- OUT: H3.S3.M8 y H3.S8.M7 (externas: Cumplimiento), hitos pares (otra sesión), `DROP`/`CONTRAER_*` en TEST/producción, despliegues.
- Ambigüedades: ver REPORTE.md (se registran al toparse con ellas, con el supuesto y a quién confirmar).

## H1 — Cierre de filas abiertas
**CA:** cada fila tomada tiene su estado real en el plan de origen, con evidencia.
**DoD:** `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-10-dec5-correcciones-impares/PLAN.md`
**Estado:** EN CURSO

### H1.S1 — Filas
| ID | Microtarea (fila origen) | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H1.S2.M2: (F1.S2.M2) Los datos de negocio se leen de su dueño, no del cliente: `grupoCerrado`, `deudasVivas`, días de mo | Según la fila de origen | Prueba dirigida con salida pegada | A MEDIAS · dec7 (ver docs/trabajo/2026-12-10-dec7-corrimp-a/REPORTE.md) |
| H1.S1.M2 | H1.S2.M3: (F1.S2.M3) Política de autorización por propiedad del recurso en cada endpoint (BOLA): el organizador o miembr | Según la fila de origen | Prueba dirigida con salida pegada | A MEDIAS · dec7 (ver docs/trabajo/2026-12-10-dec7-corrimp-a/REPORTE.md) |
| H1.S1.M3 | H3.S1.M3: (F3.S1.M3) `aporte_cobrado` por outbox; consumidor idempotente en `nucleo-financiero`; compensación si no pued | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · dec7 (ver docs/trabajo/2026-12-10-dec7-corrimp-a/REPORTE.md) |
| H1.S1.M4 | H3.S1.M4: (F3.S1.M4) Pago de la cuota con saldo de billetera (recargado por QR) y pago automático opcional | Según la fila de origen | Prueba dirigida con salida pegada | A MEDIAS · dec7 (ver docs/trabajo/2026-12-10-dec7-corrimp-a/REPORTE.md) |
| H1.S1.M5 | H3.S1.M5: (F3.S1.M5) El «confirmado» del pozo se lee del mayor, no de `monto_pagado` (L1 FLUJO-QR-003) | Según la fila de origen | Prueba dirigida con salida pegada | HECHO contra doble · dec7 [cerrada también por la mitad B] (ver docs/trabajo/2026-12-10-dec7-corrimp-a/REPORTE.md) |
| H1.S1.M6 | H3.S1.M6: (F3.S1.M6) Pago que llega después del corte: se aplica a la deuda con el fondo (H3.S3) si la hay; si no, a la  | Según la fila de origen | Prueba dirigida con salida pegada | HECHO contra doble · dec7 [cerrada también por la mitad B] (ver docs/trabajo/2026-12-10-dec7-corrimp-a/REPORTE.md) |
| H1.S1.M7 | H3.S2.M1: (F3.S2.M1) Máquina de estados de la entrega sin pasos humanos: pozo completo (cobrado más cubierto por el fond | Según la fila de origen | Prueba dirigida con salida pegada | A MEDIAS · dec7 (ver docs/trabajo/2026-12-10-dec7-corrimp-a/REPORTE.md) |
| H1.S1.M8 | H3.S2.M2: (F3.S2.M2) Puerto `ProveedorDeDesembolso` + doble con firma real en tres niveles | Según la fila de origen | Prueba dirigida con salida pegada | HECHO contra doble · dec7 [cerrada también por la mitad B] (ver docs/trabajo/2026-12-10-dec7-corrimp-a/REPORTE.md) |
| H1.S1.M9 | H3.S2.M3: (F3.S2.M3) Desembolso solo a una cuenta verificada del beneficiario, con enfriamiento tras un cambio de cuenta | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · ver fila de origen |
| H1.S1.M10 | H3.S2.M4: (F3.S2.M4) Deducciones línea por línea; suma de deducciones ≤ bruto garantizada en la base | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · ver fila de origen |
| H1.S1.M11 | H3.S3.M1: (F3.S3.M1) Fondo del grupo en cuenta segregada, porcentaje parametrizado por nivel de puntualidad, saldo leído | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M12 | H3.S3.M2: (F3.S3.M2) Cobertura automática al vencer el plazo de gracia, idempotente por obligación, con límite igual al  | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M13 | H3.S3.M3: (F3.S3.M3) Subrogación: el moroso queda debiéndole al fondo; lo que paga se imputa primero a esa deuda | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M14 | H3.S3.M4: (F3.S3.M4) Recargo por mora automático al vencer el plazo de gracia, anulable con contra-asiento si prospera e | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M15 | H3.S3.M6: (F3.S3.M5) Cierre del ciclo: devolución a cada uno de su aporte menos su parte del incobrable, calculada desde | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M16 | H3.S3.M7: (F3.S3.M6) Métrica de solvencia del fondo por grupo, con alerta | Según la fila de origen | Prueba dirigida con salida pegada | A MEDIAS · ver fila de origen |
| H1.S1.M17 | H3.S4.M1: (F3.S4.M1) Ingreso solo por enlace de invitación de un miembro, con token de propósito único y vencimiento; re | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M18 | H3.S4.M2: (F3.S4.M2) Trabajo programado (ShedLock, timeout y reintento) que inicia el grupo al completarse los cupos | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · ver fila de origen |
| H1.S1.M19 | H3.S4.M3: (F3.S4.M3) Sorteo con compromiso y revelación; orden por nivel de puntualidad (el nivel más alto elige primero | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M20 | H3.S4.M4: (F3.S4.M4) Retiro voluntario: quien no cobró recupera lo aportado (cuotas y fondo) al cierre del ciclo; quien  | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M21 | H3.S4.M5: (F3.S4.M5) Votaciones del grupo, solo para el reemplazo por invitación (el entrante toma el cupo con su turno  | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · (contra doble) La disolucion aprobada se ejecuta: grupos.acuerdo_resuelto ahora lleva tipo (nombre del contrato, DISOLUCION; esquema del evento actualizado, campo aditivo) y g |
| H1.S1.M22 | H3.S4.M6: (F3.S4.M6) Eliminar la subasta y la cesión de turno, la permuta y la condonación por voto | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · Reverificado en esta sesion: grep de subasta/cesion de turno/permuta/condonacion en servicios/grupos/src/main solo halla comentarios que declaran el retiro y pe |
| H1.S1.M23 | H3.S5.M1: (F3.S5.M1) Puerto `VerificadorDeIdentidad` (proveedor automático, sin contratar todavía: doble en tres niveles | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · Reverificado: CUVerificacionAutomaticaTest 7/7 contra Postgres real y doble del VerificadorDeIdentidad en tres niveles (evidencia/rev-kyc.CUVerificacionAutomati |
| H1.S1.M24 | H3.S5.M2: (F3.S5.M2) Retiros automáticos con controles: segundo factor, cuenta verificada, enfriamiento, monitoreo UIF;  | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · (contra doble) Puerto MonitoreoDeRetiros + columna orden_retiro.motivo_retencion (puml -> generar_ddl -> jOOQ; aplicar.sql x2 exit 0). Un retiro normal sale AUTORIZADA sin per |
| H1.S1.M25 | H3.S5.M3: (F3.S5.M3) Detección UIF disparada de verdad (hoy los reportes salen en cero), consumidores de los eventos de  | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M26 | H3.S6.M1: (F3.S6.M1) El sistema declara el incumplimiento al vencer el plazo de gracia y abre un expediente con plazo de | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · Reverificado: FirmezaTest 7/7 y CU27FirmezaTest 6/6 con reloj controlado (sin FIRME no se restringe ni se baja reputacion) (evidencia/rev-garantia.*Firmeza*). S |
| H1.S1.M27 | H3.S6.M2: (F3.S6.M2) Soporte o Riesgos resuelve el descargo; la apelación la resuelve otra persona (cuatro ojos reales,  | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · Reverificado: CU25ApelacionTest 9/9 (quien resolvio el descargo no resuelve la apelacion; expediente ajeno = 404) y ApelacionDelDescargoWebTest 8/8 (evidencia/r |
| H1.S1.M28 | H3.S7.M1: (F3.S7.M1) La calificación se calcula solo con hechos: pagos confirmados por QR y su fecha, ciclos completos,  | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · El participante reclama un error de su calificacion: POST /reclamos/propios (PARTICIPANTE; la persona sale del token, canal APP, plazo guardado). ReclamoPropioW |
| H1.S1.M29 | H3.S7.M2: (F3.S7.M2) Niveles con beneficios concretos (porcentaje menor de aporte al fondo, prioridad de turno); los nom | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · (contra doble) Reverificado: PorcentajeDelFondoDelCicloTest 8/8 contra doble de transparencia en tres niveles (evidencia/rev-garantia.aplicacion.PorcentajeDelFondoDelCicloTest |
| H1.S1.M30 | H3.S7.M3: (F3.S7.M3) Rachas (recuperables por debido proceso), insignias y logro de grupo «Grupo perfecto» (el fondo se  | Según la fila de origen | Prueba dirigida con salida pegada | A MEDIAS · Qué anda (antes y ahora): RachaDePuntualidad y GrupoPerfecto (9/9) + tabla transparencia.logro_de_grupo (append-only, UNIQUE(clave_idempotencia); puml -> genera |
| H1.S1.M31 | H3.S7.M4: (F3.S7.M4) Pantallas de nivel, racha y avance del grupo («8 de 10 pagaron») con los cuatro estados, WCAG 2.2 A | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M32 | H3.S8.M1: (F3.S8.M1) Textos nuevos de la web pública, el FAQ, el JSON-LD, el tour de la app, los errores y las plantilla | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · Reverificado: grep de las frases prohibidas en landing, apps/web y apps/movil sin resultados (evidencia/h3s4m6-h3s8m1-grep.txt). Supuesto A3 a confirmar con Pab |
| H1.S1.M33 | H3.S8.M2: (F3.S8.M2) Registro central de parámetros financieros, **editable desde el backoffice**: versionado y con fech | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |
| H1.S1.M34 | H3.S8.M3: (F3.S8.M5) Comisión: porcentaje único sobre la cuota, cobrado en el mismo QR como línea aparte; nunca sale del | Según la fila de origen | Prueba dirigida con salida pegada | A MEDIAS · Qué anda: CU-30 y CU-31 rechazan descuento y exención total (AP-CU30-06, AP-CU31-05) antes de escribir; CU31SinDescuentosTest 3/3, CU31Test 9/9 (asiento D por c |
| H1.S1.M35 | H3.S8.M4: (F3.S8.M6) Los parámetros se congelan al iniciar cada grupo; un cambio rige solo para grupos nuevos y necesita | Según la fila de origen | Prueba dirigida con salida pegada | HECHO · (registro) Reverificado: CU132CongelamientoTest 5/5 (un grupo ya iniciado conserva lo congelado), CU132Test 10/10 (quien propone distinto de quien aprueba), ParametrosWebTest |
| H1.S1.M36 | H3.S8.M5: (F3.S8.M4) Pantalla de parámetros en el backoffice: los cuatro estados, formulario con error por campo, histor | Según la fila de origen | Prueba dirigida con salida pegada | TODO · ver fila de origen |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Decisiones de negocio sin tomar | Fila no cerrable | Se implementa lo definido y se registra `DECISION_REQUIRED` con a quién confirmar |
| Colaborador ausente (servicio ajeno) | Bloqueo aparente | Doble en tres niveles (regla 65), declarado |
| Tiempo de la sesión | Filas sin tocar | Orden por dependencia; reporte con el estado real de cada una |
