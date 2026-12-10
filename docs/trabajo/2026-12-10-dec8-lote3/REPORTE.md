> **AVANCE: 2 / 14 — 14,3 %.** (14 filas del lote 3; `A MEDIAS` y `TODO` cuentan como no hechas. Los 2 HECHO: `dec5-correcciones-impares` H1.S1.M4 contra un doble declarado y `dec4-correcciones` H1.S1.M2 con base real y verificador. Las otras 12 siguen abiertas, cada una con su causa y lo que falta; ninguna se cerró con una afirmación que la evidencia no sostenga.)

# Reporte — dec8 lote 3

- Fecha: 2026-12-10 · Rama: `claude/dec8-lote3-20261210` (desde `origin/pablo/tren3-20261210`) · Plan: no tiene propio (regla de la tanda: cero filas nuevas); las filas viven en los cinco PLAN.md de origen.
- Peldaño de evidencia alcanzado: `TESTED` en H1.S1.M4 (pruebas dirigidas contra PostgreSQL 16 real; saldo de billetera y estado del periodo son dobles, regla 65). Ninguna fila llegó a `VERIFIED`: no se ejerció nada de punta a punta ni se apagó un servicio real (98.8).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| dec5-impares H1.S1.M4 (origen H3.S1.M4) | Pago automático opcional: tabla `aportes.preferencia_pago_automatico` (modelo → `generar_ddl.py`), trabajo diario 00:30 La Paz con ShedLock, cobra al vencer y solo la cuota completa, clave `auto:<id sin guiones>`; saldo y periodo de otros servicios por el puerto `DatosAjenosDelPagoAutomatico` (doble en tres niveles) | `./gradlew :servicios:aportes:integrationTest --tests '*CU21PagoAutomaticoTest'` y regresión `:servicios:aportes:test :servicios:aportes:integrationTest` | PASS 5/5 y 402 pruebas / 0 fallos · `docs/trabajo/2026-12-10-dec5-correcciones-impares/evidencia/h3s1m4-pago-automatico-junit.xml`, `evidencia/aportes-regresion.txt` |
| dec4-correcciones H1.S1.M2 | Huecos BOLA de `garantia`, `entregas` y `aportes` en 0 | `python3 -I scripts/verificar_matriz_negativa.py` + `:servicios:{garantia,entregas,aportes}:webTest` | PASS · 78/117/129 pruebas, 0 fallos · `evidencia/matriz-negativa.txt`, `evidencia/webtest-conteo.txt` |

Se registró además un arreglo mínimo declarado en `CU21CobrarAporte`: el actor de sistema no es una fila de `identidad.usuario`, así que `registrado_por` va NULL (la FK lo permite) en vez de violarla. Sin él, ningún cobro con contexto de sistema podía registrarse.

Dinero (91.6): asiento: no se tocó la contabilización, el pago automático llama al mismo `CU21PagarConSaldo` que el pago manual (un asiento D saldo de usuarios / H saldo de grupos, verificado en dec3). Idempotencia ejecutada: la prueba «doble disparo» corre dos veces y hay 1 pago. Reversa: sin cambios (la de CU-14). Redondeo: no aplica (sin división). Cuadre contra el mayor: no cubierto (el mayor es de otro servicio).

## A medias
### dec4-correcciones H1.S1.M4 — huecos restantes de la matriz negativa
- Qué anda: el tope bajó de 104 a 12 con `--bajar-tope` (`docs/auditoria-produccion/matriz-negativa-tope.json`).
- Qué no anda: 12 endpoints sin prueba con actor ajeno: `auditoria.descargarExportacion`, `grupos.canjearInvitacion`, `organizador.aprobarTarea` y `anotarEjecucion`, 8 de `publicidad`.
- Qué falta exactamente: leer cada caso de uso y escribir el test negativo real (sin tocar `EXCEPCIONES`).
- Dónde quedó: rama `claude/dec8-lote3-20261210`, compila.

### dec5-impares H1.S1.M1 — datos de negocio leídos de su dueño
- Qué anda: puertos `SaldoDelPozoEnElMayor` y `DeudaConElFondo` con doble (dec7).
- Qué no anda: `diasMora`/`montoInvolucrado`/posiciones (`garantia`) y `deducciones` (`entregas`) siguen viniendo del cliente.
- Qué falta: endpoints en `nucleo-financiero`/`aportes` y adaptadores con circuito, luego la versión nueva del contrato (96.4). Depende de la fila H1.S1.M16.
- Dónde quedó: sin cambios de código.

### dec5-impares H1.S1.M2 — BOLA por propiedad
- Qué anda: matriz estática en 12 huecos (ver arriba).
- Qué no anda: esos 12.
- Qué falta: igual que dec4 M4.
- Dónde quedó: ídem.

### dec5-impares H1.S1.M7 — entrega sin pasos humanos
- Qué anda: la saga automática hasta el fondeo.
- Qué no anda: autorización y emisión siguen siendo actos de operador.
- Qué falta: camino de actor SISTEMA en `CU22LiquidarEntrega`/`CU28EmitirDesembolso`, encadenado en `EntregaAutomatica`, endpoints manuales a 410 y reescribir 40+ pruebas. Se dejó a propósito: solapa con la sesión de pares (H2.S1.M8) sobre los mismos archivos (regla 70.4.2).
- Dónde quedó: sin código.

### dec5-impares H1.S1.M16 — solvencia del fondo
- Qué anda: evaluación, aviso por outbox y trabajo diario contra un doble (dec5/dec6).
- Qué no anda: adaptador real de `SaldoDelFondoEnElMayor`.
- Qué falta: **decisión de diseño** (`DECISION_REQUIRED`, Pablo/Contabilidad): el mayor solo tiene la cuenta de sistema `FONDO_GARANTIA` por moneda (`CuentasDeSistemaRepositorio.java:54`); no hay cuenta por grupo. Crearla sería inventar una pieza de dominio (regla 00.1). Después: endpoint en `nucleo-financiero` + pacto + adaptador.
- Dónde quedó: sin código en esta sesión.

### dec5-impares H1.S1.M30 — Grupo perfecto
- Qué anda: dominio, tabla y caso de uso (dec7).
- Qué no anda: nada dispara el logro ni lo consume `garantia`.
- Qué falta: evento de cierre de ciclo en `grupos`, adaptador de `PeriodosDelCiclo`, consumidor en `garantia`.
- Dónde quedó: sin cambios.

### dec5-impares H1.S1.M34 — comisión en el mismo QR
- Qué anda: CU-30/CU-31 rechazan descuento y exención total (dec7).
- Qué no anda: la línea de comisión no viaja aparte en el QR; sigue `exencion_comision`.
- Qué falta: línea en la orden de cobro con contrato versionado; retirar `exencion_comision` (expandir-migrar-contraer sobre TEST: destructivo, de Pablo).
- Dónde quedó: sin cambios.

### dec5-tanda2 H1.S1.M3, M5, M6; endurecimiento H1.S1.M2; l3l5 H1.S1.M17
- M3: no empezada; sin pasarela (P-15) no hay plazo y particionar rompe la FK de `historial_estado_webhook`. M5/M6: triage actualizado en su fila; cruzan sesiones hermanas, Flutter/Angular sin runner. Endurecimiento M2: exige Flutter, navegador y lector de pantalla, ausentes en el contenedor, y reescribir el arnés H14 (ADR-056). M17: `DROP COLUMN` sobre TEST, acción destructiva reservada a Pablo.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| l3l5 H1.S1.M17 | TODO | autorización de Pablo con respaldo restaurado y probado |
| dec5-tanda2 H1.S1.M3 | TODO | P-15 (pasarela) fija el plazo |
| dec5-tanda2 H1.S1.M5 / M6 | TODO | D25 + sesiones de pares |

## Evidencia
`docs/trabajo/2026-12-10-dec8-lote3/evidencia/`: `matriz-negativa.txt`, `matriz-negativa-selftest.txt`, `webtest-conteo.txt`, `aportes-regresion.txt`, `gates.txt`. `docs/trabajo/2026-12-10-dec5-correcciones-impares/evidencia/h3s1m4-pago-automatico-junit.xml`.

## No cubierto
Endpoint para encender la preferencia de pago automático (contrato versionado); adaptadores HTTP reales de saldo y periodo (hoy responden vacío y el trabajo no cobra); caída real de un servicio dueño (98.8.4); traza con `correlationId`; ningún E2E; ningún cambio visual.

## Desvíos del plan
Ninguna fila nueva. La clave del cobro es `auto:<id sin guiones>` y no `auto:<obligacionId>` literal: la referencia del saldo (`SALDO-<obligacion>-<clave>`) tiene tope 80 en la base y con guiones no cabía.

## Riesgos residuales
Con el adaptador por omisión el pago automático no cobra nada en producción hasta que existan los endpoints de los dueños (falla cerrado, a propósito). La preferencia es por participante, no por persona.

## Decisiones y ambigüedades
Supuestos a confirmar con Pablo: (1) preferencia por participante; (2) `levantarRestriccion` lo ejerce cobranza (`COBRANZA_GESTIONAR`); (3) M16 necesita decidir si el fondo por grupo es cuenta contable o libro auxiliar.
