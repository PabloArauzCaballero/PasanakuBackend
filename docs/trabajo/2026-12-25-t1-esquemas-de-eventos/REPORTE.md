# Reporte — Los esquemas de los eventos dicen lo que se publica

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h18`
- Peldaño de evidencia alcanzado: `TESTED`. Falta CI.

## Qué había
36 de los 242 esquemas no decían lo que el código publica. Nadie los comprobaba. En producción no rompía nada: ningún servicio los
usa al publicar ni al consumir, y no hay evidencia de que se hayan subido a un registro.

Regenerar con el guion como estaba **empeoraba**: borraba los de cuatro eventos que se siguen emitiendo (tres de dinero) y cambiaba
tipos escritos a mano por «cualquier cosa».

## Lo que cambia y quién lo oye
| Evento | Cambio | Quién lo oye | Efecto |
|---|---|---|---|
| `grupos.ciclo_cerrado` | `usuarioIds` pasa a obligatorio | transparencia | ninguno: no lo lee |
| `garantia.fondo_devuelto` | `devoluciones` pasa a obligatorio | núcleo financiero (dos oyentes) | ninguno: ya viajaba siempre |
| `aportes.aporte_revertido` | `canal` y `usuarioId` cambian de lugar en el archivo | — | ninguno |
| `nucleo_financiero.retencion_liberada`, `retencion_ejecutada` | sólo declaraban 2 de los 7 datos; se escribieron los que faltaban | publicidad (la primera); nadie (la segunda) | ninguno: ya viajaban |
| `conversaciones.evento_publicado` | `mensajeId` pasa a opcional; `version` admite texto o número | conversaciones | ninguno: lo lee de las dos formas |
| 7 más | sólo el archivo de origen en la descripción | — | ninguno |
| 13 nuevos | 10 de garantía, 2 de grupos, 1 de kyc: se emitían sin esquema | — | se agregan |
| 9 borrados | 8 de organizador y `nucleo_financiero.retiro_autorizado` | nadie | nadie los emite ni los oye |

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La tabla de arriba | lectura de emisores y oyentes | — |
| H1.S1.M2 | Lo escrito a mano se conserva y se comprueba | `python3 -I scripts/test_registrar_esquemas.py` | PASS, 8 |
| H1.S1.M3 | 246 esquemas, 0 con deriva | `python3 scripts/registrar_esquemas.py extraer --verificar` | PASS |
| H1.S1.M4 | Paso `6b8` de CI, y en `regenerar.sh` y `antes_de_subir.sh` | `python3 scripts/test_controles_en_rojo.py esquemas` | PASS, 3 fallas vistas |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
antes:   extraer --verificar: 242 esquemas en el codigo, 242 en disco, 36 con deriva
después: extraer --verificar: 246 esquemas en el codigo, 246 en disco, 0 con deriva

PASS esquemas de eventos · el codigo manda un dato nuevo
PASS esquemas de eventos · uno escrito a mano que ya no cumple
PASS registrar_esquemas · sin nada que mirar
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- 52 tipos siguen sin esquema: arman la carga de formas distintas o en otra clase.
- De los cuatro escritos a mano, en tres el código no dice las claves en un lugar que el guion lea: si cambian, no lo ve.
- No se miró el servidor de TEST.

## Desvíos del plan
Se corrigió el extractor antes de regenerar; no estaba previsto.

## Riesgos residuales
Si algún día se suben a un registro que exija compatibilidad hacia atrás, volver obligatorio un dato puede ser rechazado. Hoy no hay ninguno.

## Decisiones y ambigüedades
`conversaciones.evento_publicado` manda `version` como texto en un lugar y como número en otro. No se cambió: el oyente acepta los dos.
Conviene que quien tenga conversaciones lo unifique.
