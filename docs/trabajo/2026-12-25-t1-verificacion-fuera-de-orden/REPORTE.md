# Reporte — Identidad aprobada que llega antes que la iniciada

> **AVANCE: 6 / 6 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h15`
- Peldaño de evidencia alcanzado: `VERIFIED` para la puesta al día (dos servicios reales); `TESTED` para el oyente. Falta CI.

## Qué pasaba
`kyc.verificacion_iniciada` y `kyc.verificacion_resuelta` viajan por dos tópicos y no hay orden entre ellos. Si la aprobada llegaba
primero, la cuenta todavía estaba incompleta: el oyente no la activaba y **daba el aviso por atendido**. Después llegaba la iniciada
y la cuenta quedaba en revisión para siempre, sin mensaje que reprocesar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La aprobada se rechaza, se reintenta y activa cuando llega la iniciada | `*CUActivacionPorKyc*` | PASS; sin el arreglo, FAIL |
| H1.S1.M2 | ALR-41 cuenta a quien quedó trabado hace más de 15 minutos | `evaluar_alarmas.py` contra una base con el caso | en orden → DISPARADA (1) → RESUELTA |
| H1.S1.M3 | kyc responde por la última verificación y el documento de hoy | `*CUAprobadasVigentes*` | PASS; sin mirar la última, FAIL |
| H1.S1.M4 | Sólo activa las confirmadas; no toca suspendidas, bloqueadas, de baja ni con medida en curso | `*CUPuestaAlDia*` | PASS; sin mirar la medida, FAIL |
| H1.S1.M5 | Corrida real de punta a punta | ver Evidencia | PASS |
| H1.S1.M6 | El instructivo ya no pide arrancar sin web | ver Desvíos | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Suites completas con rol real y base real: identidad 513, kyc 79 y auditoría 122, sin rojos; `check` de los tres en verde.

Los dos servicios levantados, con cinco cuentas sintéticas: 1 aprobada y vigente, 2 aprobada con el documento vencido ayer,
3 aprobada pero suspendida, 4 en revisión sin aprobar. Columnas: estado, nivel, roles, registros en la bitácora.
```text
### CONTAR
salida 0
puesta al dia de aprobadas (CONTAR): 3 cuenta(s) en revision, 1 confirmada(s) por kyc, 0 activada(s)
E2E-0|ACTIVO|NINGUNO|0|0
E2E-1|PENDIENTE_VERIFICACION|NINGUNO|0|0
E2E-2|PENDIENTE_VERIFICACION|NINGUNO|0|0
E2E-3|SUSPENDIDO|NINGUNO|0|0
E2E-4|PENDIENTE_VERIFICACION|NINGUNO|0|0
### APLICAR
salida 0
puesta al dia de aprobadas (APLICAR): 3 cuenta(s) en revision, 1 confirmada(s) por kyc, 1 activada(s)
E2E-0|ACTIVO|NINGUNO|0|0
E2E-1|ACTIVO|BASICO|1|1
E2E-2|PENDIENTE_VERIFICACION|NINGUNO|0|0
E2E-3|SUSPENDIDO|NINGUNO|0|0
E2E-4|PENDIENTE_VERIFICACION|NINGUNO|0|0
### CONTAR
salida 0
puesta al dia de aprobadas (CONTAR): 2 cuenta(s) en revision, 0 confirmada(s) por kyc, 0 activada(s)
E2E-0|ACTIVO|NINGUNO|0|0
E2E-1|ACTIVO|BASICO|1|1
E2E-2|PENDIENTE_VERIFICACION|NINGUNO|0|0
E2E-3|SUSPENDIDO|NINGUNO|0|0
E2E-4|PENDIENTE_VERIFICACION|NINGUNO|0|0
### APLICAR con kyc caido
salida 1
ERROR · Application run failed
E2E-0|ACTIVO|NINGUNO|0|0
E2E-1|PENDIENTE_VERIFICACION|BASICO|1|1
E2E-2|PENDIENTE_VERIFICACION|NINGUNO|0|0
E2E-3|SUSPENDIDO|NINGUNO|0|0
E2E-4|PENDIENTE_VERIFICACION|NINGUNO|0|0
```
En el último caso se volvió a poner la cuenta 1 en revisión a mano y se apagó kyc: no activó a nadie y terminó con error.

- Artifact de capturas: ninguno, sin cambio visual.

## Seguridad (regla 90.6)
1. **Amenaza:** activar a una persona sin identidad vigente, o reactivar a una suspendida.
2. **Control:** `CuentasPorActivarRepositorio.activarSinMedida` (la condición va en la escritura) y
   `RegistroRepositorio.aprobadasVigentes` (manda la última verificación y el documento de hoy). La ruta de kyc es sólo para
   `SERVICIO_IDENTIDAD`.
3. **Prueba:** `noTocaLasDemas`, `suspendidaEnElMedio`, `mandaLaUltima`, `AutorizacionNegativaTest.internasSoloParaIdentidad`.
4. **Resultado:** en verde.
5. **Riesgo residual:** entre la respuesta de kyc y la activación pasan milisegundos; un cambio de kyc en ese hueco no se ve.

## No cubierto
- No se corrió nada en TEST ni se sabe si hoy hay personas trabadas: lo cuenta D1.
- El viaje por Kafka hasta la cola de fallos no se ejercitó acá para este oyente; usa el mecanismo común de la plataforma.
- El evaluador de alarmas todavía no corre en el servidor.

## Desvíos del plan
- El instructivo de reproceso indicaba arrancar sin web. `identidad` no arranca así: se probó, y se quitó esa línea. En los demás
  servicios no se probó, pero tampoco la necesitan: `run` no publica puertos.
- `AlarmasContratoTest` contaba «cinco» alarmas a mano; ahora cuenta las de su lista, y se agregó la nueva.

## Riesgos residuales
Si la aprobada llega con la cuenta suspendida, se da por atendida; al levantarse la suspensión, la cuenta vuelve a revisión. ALR-41
lo muestra y la puesta al día lo resuelve.

## Decisiones y ambigüedades
- La puesta al día no activa cuentas `INCOMPLETO_KYC`: ahí falta la iniciada, y se resuelve reprocesándola.
- Los 15 minutos de ALR-41 son sintéticos, igual que los otros umbrales de ese archivo.
