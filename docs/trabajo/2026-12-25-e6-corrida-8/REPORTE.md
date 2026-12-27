> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Corrida 8 de TEST

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h28`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | #1162 (e49283b03), #1164 (a972924c4), #1109 (0a2cd5d79) y #983 (412d8aab3) en una rama | `verificar_boveda.py` | PASS |
| H1.S1.M2 | ALR-11 también vigila el reparto al terminar un grupo (CU-215) | `:plataforma:comun-pruebas:contractTest` | PASS |
| H1.S1.M3 | Se puede reversar el reembolso de una cuota; el de un recargo que salió del fondo de garantía se rechaza | `:servicios:nucleo-financiero:integrationTest` | PASS |
| H1.S1.M4 | Seis ejemplos del simulador traen `cuentaSuspendida` | `yarn workspace @aportaya/simulado test:front` | PASS, 711 |
| H1.S1.M5 | Suites, controles, front y esquema | abajo | PASS |

## A medias
Ninguna.

## Pendiente
Sumar las puntas de las corridas 5 y 6 cuando F1 las pase.

## Evidencia
Casos/fallas por servicio (unidad, web, integración con su rol real):
```text
aportes 132/0 154/0 416/0
auditoria 97/0 101/0 128/0
conversaciones 23/0 136/0 189/0
cumplimiento 49/0 142/0 431/0
entregas 97/0 121/0 286/0
erp 16/0 52/0 157/0
garantia 170/0 98/0 294/0
grupos 154/0 244/0 453/0
identidad 285/0 248/0 552/0
inversiones 36/0 38/0 163/0
kyc 25/0 99/0 75/0
notificaciones 210/0 98/0 366/0
nucleo-financiero 178/0 196/0 1110/0
organizador 20/0 67/0 60/0
publicidad 135/0 203/0 460/0
tarifas 83/0 114/0 225/0
transparencia 61/0 76/0 209/0
```
Contratos, barrido y formato: 0. Todos los pasos de «La boveda y el esquema no divergen», sin los que usan docker: en verde. Front (sin los dos paquetes de Dart): lint,
tipos, pruebas, accesibilidad y build del backoffice en verde. Esquema aplicado dos veces sobre #1162, dev y test con datos: OK.
Artifact de capturas: ninguno, la unión no suma cambios visuales propios.

**Dinero (91.6).** El único cambio propio es qué reversos se aceptan. Un recargo devuelto desde el fondo no se reversa porque `garantia` no sabe volver a sumarlo. Prueba:
`CUReembolsoDeRecargoTest` (el fondo queda en 15,00 y no cambia). El de una cuota: `CU14UnaSolaDevolucionTest` y `CU14PactoConAportesTest`, con cuadre.

## No cubierto
- El CI, los E2E del backoffice y del portal, y las pruebas de Dart.
- Garantía, aportes, grupos, entregas, publicidad, identidad, auditoría, erp, transparencia, organizador e inversiones corrieron su integración antes de sumar el soporte,
  que no toca su código. Su capa web y sus contratos sí corrieron después.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- ALR-12, ALR-33 y ALR-34 no avisan todavía: ver el reporte de la unión de alarmas.

## Decisiones y ambigüedades
- La regla de reversar un reembolso la leyó E11, dueña de CU-19, y no encontró un caso sin cubrir.
