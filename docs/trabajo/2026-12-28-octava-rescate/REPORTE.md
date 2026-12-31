> **AVANCE: 14 / 19 — 73,7 %.** A MEDIAS 1 · DESCARTADO 4 (no suman).

# Reporte — Octava: rescate de código sin unir

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-recorridos-20261227` (PR #1220)
- Peldaño: TESTED (pruebas dirigidas, sin Docker). Sin verificación en runtime ni CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cuotas, condición 182 (`edd70ada14`) | suites de `garantia` y `aportes` | PASS ([salida](evidencia/bloque-1.txt)) |
| M3, M6 | Sin respuesta de kyc o identidad no se afirma que falte la verificación | gradle dirigido | PASS ([salida](evidencia/octava-final.txt)) |
| M7–M9 | Cobro sin cuenta, sus avisos y el titular del aviso | `integrationTest` dirigido (la primera vez que corre sin fallar) + Flutter | PASS, 8/8 ([salida](evidencia/revision.txt)) |
| M10 | Turno en proceso | gradle dirigido + Flutter | PASS |
| M14–M16 | Aviso de retiro igual, compra en duda, prueba de alarma reservada | gradle / Flutter | PASS |

Además: séptima `ed537ea0e` unida; versiones aportes 4.20.0, garantia 7.1.0, entregas 7.3.0, grupos 3.22.0.

## A medias
### M17 — SBOM aunque falle el escaneo
- Qué anda: el cambio está en `.github/workflows/ci.yml`.
- Qué no anda: nada observado.
- Qué falta: verlo en una corrida de CI con el escaneo fallando.
- Dónde quedó: en la rama.

### M19 — axe del tablero
- Qué anda: typecheck y lint del backoffice en verde.
- Qué no anda: nada observado.
- Qué falta: correr `accesibilidad.e2e.ts` con navegador.
- Dónde quedó: en la rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| M11, M12 (`58ee09fcfe`, `fcad761831`) | BLOQUEADO | publicidad publica `reclamo` en la compra y `POST /publicidad/compras/{id}/reclamo/respuesta`; sin eso la pantalla sería fachada |
| M20 retirar CU-21 | BLOQUEADO | decisión del dueño: borra la única emisión de orden QR que CU-21 describe y unas 18 pruebas de comisión |
| M21 anular factura | BLOQUEADO | decisión del dueño: quién propone y aprueba, plazo y registro ante el SIN |
| Alarma del pozo sin cuenta (revisión) | TODO | falta una alarma cuando pasa el recordatorio y sigue sin cuenta (`AvisoDeCobroSinCuenta.java:45`); hoy la entrega automática está apagada |
| M2, M13, M18 | DESCARTADO | M2 lo lleva otra sesión; M13 y M18 ya estaban en la rama |

## Evidencia
[evidencia/bloque-1.txt](evidencia/bloque-1.txt) · [evidencia/octava-final.txt](evidencia/octava-final.txt)

## No cubierto
CI. Cuatro pruebas de `mi_cuenta_de_cobro_test.dart` fallaban por correrlas sin `--dart-define=PAGOS_DE_PRUEBA=true`, que la CI
sí pasa; con esa opción, 20 de 20 junto a `turno_en_proceso_test.dart`. Siete clases Kafka de notificaciones y los `contractTest` de arranque (piden Docker); de `integrationTest` de entregas y
grupos hubo corridas anteriores a la última unión de la séptima. Kafka, e2e, accesibilidad e imágenes de referencia
(Linux). Sin prueba visual.

## Desvíos del plan
`76de9aed43` no se trajo (lo lleva quien tiene CU-134). Al cerrar se movió el escenario de `AP-CU68-21` a CU-69, junto a
su prueba, y se agregaron a las tablas de CU-26 y CU-27 los códigos 26-08 y 27-08, que ya existían.

## Riesgos residuales
- **Unión con #1219:** su `consultarRestriccion` (garantia 7.0.0) responde solo por la propia persona; el de esta rama
  todavía deja consultar a otra con `GRUPO_ADMINISTRAR`. **Vale la de #1219**, y esta rama suma encima `AP-CU27-09` (7.1.0).
- **Orden de despliegue:** `aportes` antes que `garantia` (`finDeGracia`); publicar contratos antes que la app.
- **Semillas:** cambian eventos y plantillas (`15-eventos-y-plantillas.json`, avisos `COBRO_*`): hay que aplicarlas al desplegar.
- **Variables de entorno nuevas:** no se ven nuevas en los `application*.yml` respecto de la séptima.

## Decisiones y ambigüedades
CU-21 y «anular factura»: ver Pendiente. A confirmar con Pablo.

## Cierre del 2026-12-30

Hechas M11, M12, M19 y M21; M20 descartada por la decisión del dueño sobre la comisión por QR. Queda M17: el SBOM con el
escaneo en rojo solo se ve cuando una corrida de CI tenga ese rojo. Esto reemplaza lo que arriba dice de esas filas. Detalle y salidas: [`../2026-12-30-cien-por-ciento/compras/REPORTE.md`](../2026-12-30-cien-por-ciento/compras/REPORTE.md).

## Actualización 2026-12-30 (recorridos2)
H1.S1.M17: HECHO, ver evidencia/H1.S1.M17-sbom-con-escaneo-rojo.txt. Las secciones de arriba son del cierre anterior.
