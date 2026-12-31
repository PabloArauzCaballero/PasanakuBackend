> **AVANCE: 9 / 9 — 100 %.** H1.S4.M1 se cerró el 2026-12-31: ver [2026-12-31-final-e17](../2026-12-31-final-e17/REPORTE.md). Lo de abajo es del 2026-12-29 y no se reescribió.

- Fecha: 2026-12-29. Plan: [PLAN.md](./PLAN.md). Rama: claude/f1-cierre-e17-20261227, con la septima (ed537ea0e) unida.
- Peldaño: TESTED en identidad, grupos, aportes y publicidad. Nada verificado en un ambiente desplegado.

## Completado
| ID | Que | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `GET /identidad/medidas-cuenta/mia` | `:servicios:identidad:integrationTest --tests '*CU134*'` | en verde |
| H1.S1.M2 | Guion de rutas llamadas sin contrato | `python3 scripts/verificar_rutas_llamadas.py` | rc=0 |
| H1.S1.M3 | Doble de la app con los campos del contrato | `flutter test test/cuenta_suspendida` | 16 en verde (2026-12-28) |
| H1.S2.M1 | Textos para la persona, avisos de la medida y desde cuando queda avisada | identidad `test`, `webTest`, `integrationTest` dirigido | E1, E2 |
| H1.S2.M2 | Plazos en hora de Bolivia y recalculo | igual | E1, E2 |
| H1.S3.M1 | Tope de correos por red al entrar, recuperar y reenviar | identidad `integrationTest` `*Cupo*` `*DesafioPor*`; publicidad `*CU145*` | E1, E2, E3 |
| H1.S3.M2 | Lo que se busca de una persona no viaja en la direccion | identidad `webTest`, `contractTest`, `testBarrido` | E1 |
| H1.S4.M2 | Generar cuotas a mano pide motivo; se cobra solo a quien ya firmo; con la cuenta suspendida se ven las cuotas | aportes y grupos `test`, `webTest`, `integrationTest` dirigido | E1, E3 |

Ademas, traido fuera de las filas del plan: la firma depende del estado de la cuenta (4aed5820d5, a6d959320a, sin PAGO_CUOTA) y el
personal sin permiso no lee el motivo de una medida (ce3f252b28, permiso PARTICIPANTES_MEDIDA_MOTIVO_LEER).

Tras la revision (2026-12-29): el portal permite proponer con los hechos, escribir y revisar los textos, registrar el aviso
entregado a mano y confirmar con las razones; y el pago automatico no se enciende sin haber firmado.

```text
backoffice typecheck rc=0 · lint rc=0 · specs de cumplimiento y errores de gobierno 555/555 · test:a11y 130/130
aportes test 137 · webTest 184 · testBarrido 4 · integrationTest *PagoAutomatico* 65 · 0 fallas
identidad integrationTest *CU134* 79 · testBarrido 4 · 0 fallas (ya con R-SEG-35 y R-SEG-36)
scripts/verificar_*.py -> todos rc=0
```

## A medias
ninguna

## Pendiente
| ID | Estado | Que falta |
|---|---|---|
| H1.S4.M1 | TODO | Segunda persona y bandeja: 480046f9a1, 57ff53134e, 1b10c18fd2, 954bd59afc, 593a0fb7ae, 75d0bf8729, 8971ec12dd, f4d6366e83, 9aa67b91a3, d840bcd1b1, 243671f1ed, 96a08365a8, a0591745b5, ba99469746, 32777a9098, 7d98c8e87b (ver CLASIFICACION.md). No se empezo; se cruza con #1218. |

## Evidencia
```text
E1 (cierre, modulos identidad, grupos, aportes, publicidad, comun-pruebas)
identidad   test 382 · webTest 299 · testBarrido 4   · 0 fallas
grupos      test 163 · webTest 290 · testBarrido 2   · 0 fallas
aportes     test 137 · webTest 184 · testBarrido 4   · 0 fallas
publicidad  test 268 · webTest 262 · testBarrido 2   · 0 fallas
comun-pruebas test 84 · 0 fallas
corepack yarn workspace @aportaya/backoffice typecheck -> rc=0
scripts/verificar_*.py -> todos rc=0
testClasses y spotlessCheck de los cinco modulos -> en verde (spotlessCheck repetido solo: el guion de base sin Docker
parcha BaseDePrueba mientras corre y eso habia hecho fallar el de comun-pruebas)
E2 (integracion dirigida de identidad, base local sintetica)
549 pruebas, 21 fallas de CupoPorRedRepositorioTest y CU04CuentaSuspendidaFirmaTest (defecto de las pruebas al portarlas);
corregidas y repetidas solo esas dos clases: 4/4 y 17/17. ArranqueYRecorridoDelContratoTest: 1/1 en la repeticion.
E3 (integracion dirigida)
grupos 115 · aportes 268 · publicidad `*CU145*` rc=0 · 0 fallas
```

## No cubierto
- La integracion completa, Kafka, e2e e imagenes quedan para la CI de la union.
- App: no se corrieron sus pruebas; no se cambio su codigo.
- `identidad.medida_cuenta_para_avisar` no tiene oyente en esta rama (declarado en eventos-sin-oyente.json): el aviso a la persona
  no sale todavia. Se registra a mano desde el portal.
- El portal (proponer, textos, aviso, confirmar) se probo con sus specs y el backend simulado; no contra identidad real ni en un
  navegador, sin capturas.

## Desvios
- El 2026-12-28 se dio CU134 en verde sin que su integracion hubiera corrido; corrio despues y destapo un defecto (531c147672).
- Se agrego en DesafioConRespaldo la sobrecarga de `emitir` con la red, que el original no tenia: sin ella la red se perdia.

## Riesgos
- Contratos incompatibles: identidad `GET /usuarios/por-telefono` contesta 410 y rechaza `busqueda` en la direccion;
  aportes 4.19.0 exige `motivo` al generar cuotas a mano.
- Plata: esta rama emite `identidad.salidas_actualizadas`; sus dos oyentes (nucleo-financiero y entregas, mismo pacto) llegan con
  el PR #1217 en la misma union. Sin #1217 el aviso no lo escucha nadie, que es como esta hoy dev.
- Plata y persona suspendida: la plata queda dentro mientras dure la medida (igual que antes), pero puede pagar la cuota, ver,
  apelar y pedir soporte.
- Despliegue, despues de `identidad` nuevo y sin replicas anteriores: correr `docs/operacion/plazos-de-medida-contar.sql` (solo
  lectura) y despues `docs/operacion/plazos-de-medida-recalcular.sql`; los casos decididos o firmes antes de tiempo los revisa
  Cumplimiento.
- Pago automatico: encenderlo exige haber firmado. Una preferencia encendida antes de este cambio no se apaga sola; sin firma no
  se le cobra (grupos no da titular) y empezaria a cobrarse al firmar.
- Permisos: PARTICIPANTES_MEDIDA_MOTIVO_LEER es nuevo; hay que sembrarlo antes de desplegar identidad.
- Base: columna `avisada_por` (columnas_agregadas.sql), tablas nuevas y R-SEG-35/36; aplicar el SQL antes de los servicios.
- Medidas guardadas con el plazo viejo: ver docs/operacion/medidas-con-plazo-anterior.sql.

## Decisiones
- Pagar la cuota con saldo y comprar entre personas no piden codigo: se omitio la excepcion PAGO_CUOTA.
- El codigo de la operacion retirada es AP-CU69-21: AP-CU69-20 ya lo usa grupos.
