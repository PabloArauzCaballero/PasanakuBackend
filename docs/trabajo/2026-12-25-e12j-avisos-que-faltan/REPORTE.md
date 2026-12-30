> **AVANCE: 7 / 7 — 100 %.**

# Reporte — Fin del pasanaku, pago automático apagado, reclamo de entrega y pago sin aplicar (E12)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h10`, une `-h12` (8eae52ca3) y `-h9` (7ad34ecff) · Peldaño: `TESTED` contra dobles

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Lo de compras vive en `LecturaDeCompras`, sin cambiar qué avisa | `LecturaDeMovimientosTest` | PASS |
| H1.S1.M2 | «Tu pasanaku terminó», uno por persona | `AvisosQueFaltabanRepositorioTest` | PASS |
| H1.S1.M3 | «Apagamos el pago automático»: de noche queda en la app y al teléfono sale a las 8:00 | la misma | PASS |
| H1.S1.M4 | Reclamo de entrega abierto, con su fecha, y resuelto, con un texto por resultado | la misma | PASS |
| H1.S1.M6 | Pago por QR recibido y sin aplicar: «no pagues de nuevo», y cómo se resolvió | la misma | PASS |
| H1.S2.M1 | Regresión con las dos ramas unidas | ver Evidencia | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | TODO | Que publiquen sus eventos E11 (fin del grupo), E1 (#1040), E3 (reclamos) y E6 (pago sin aplicar). **Hasta entonces ninguno de estos avisos sale** |

## Cierre del 2026-12-30 (rama `claude/cien-avisos-20261230`)
H1.S1.M5: los cinco dobles que quedaban con productor pasan a `contratos/pactos/`. Salida en
[`evidencia/pactos-definitivos.txt`](./evidencia/pactos-definitivos.txt).

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 509 0 0 0
garantia 513 0 0 0
entregas 478 0 0 0
aportes 641 0 0 0
semilla 1 rc=0 76|236|261
semilla 2 rc=0 76|236|261
```
- **Dinero (regla 91.6).** No mueve ni calcula importes.
- **Seguridad (regla 90).** Sin importes ni nombres en la pantalla bloqueada. El motivo interno no se muestra.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Los eventos reales: todo corre contra dobles declarados en `pactos-en-camino/`.
- Un teléfono y un correo reales, y el servidor de TEST.

## Desvíos del plan
- Se sumó el pago sin aplicar (H1.S1.M6). El primer texto pedido se descartó: en el caso de #1047 no se cobró nada, y decir «no pagues
  de nuevo» habría hecho caer a la persona en mora.

## Riesgos residuales
- El aviso del pago automático no sale si `aportes` no sabe quién es la persona. E1 las lista aparte.

## Decisiones y ambigüedades
- El reclamo resuelto no dice que la plata ya se movió: eso lo dice el aviso del movimiento.
- Los avisos de compras abren el centro de avisos hasta que la ruta de «Mis compras» esté en `dev`.
