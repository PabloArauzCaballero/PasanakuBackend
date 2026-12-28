> **AVANCE: 7 / 8 — 87,5 %.** Falta la regresión completa de H2. El negocio frenado no pudo pedir el retiro; el recorrido dio 5 PASS y 0 FAIL en una base limpia.

# Reporte — octava: recorrido del retiro de un negocio frenado

- Fecha: 2026-12-28 · [PLAN.md](./PLAN.md) · Rama: local `claude/f1-erp-octava-20261227`, subida a `claude/f1-cierre-erp-20261227`
- Peldaño: `VERIFIED_FUNCTIONAL_ONLY` (por API, sin pantallas).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 18 de 18 servicios sanos | `despliegue/ensayos/ciclo_central_stack.sh --sin-build` | PASS |
| H1.S1.M2 | El negocio vende 300.00 y tiene cuenta de cobro verificada por otra persona | `python3 recorrido.py` | PASS `venta`, `cuenta` |
| H1.S1.M3 | Frenado: 409 `AP-CU149-06`, ninguna orden nueva, billetera igual | ídem | PASS `frenado` |
| H1.S1.M4 | Publicidad apagada: 503, ninguna orden nueva (ver No cubierto) | ídem | PASS `publicidad apagada` |
| H1.S1.M5 | Pila, volúmenes y secretos temporales borrados | `ciclo_central_stack.sh --bajar` | PASS |

Control: liberado y con publicidad arriba, el mismo retiro se pide (201, una orden).

## A medias
### H2.S1.M3 — Regresión de los módulos tocados
- Qué anda: las pruebas dirigidas de H2.S1.M1 y M2 pasan (rc=0).
- Qué no anda: todavía no hay resultado de las suites completas.
- Qué falta exactamente: que terminen las suites de `comun-web`, `erp`, `cumplimiento` y los verificadores.
- Dónde quedó: subido con `[skip ci]`; compila.

H2 en corto: erp guarda la huella de idempotencia sellada con una llave derivada de la que ya usa. Al desplegar, un
reintento de erp iniciado antes del cambio puede recibir 409 `AP-CU00-01` mientras dure la vigencia de su clave.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Dictamen para encender los retiros fuera de una prueba | BLOQUEADO, `DECISION_REQUIRED` | El dictamen de quien corresponde. Esta corrida **no** significa que exista. |

## Evidencia
[evidencia/recorrido.txt](./evidencia/recorrido.txt), con datos personales y tokens enmascarados. Capturas: ninguna, no hubo cambio visual.

```text
==> venta: PASS — HTTP 201
==> cuenta: PASS — HTTP 200 y 200
==> frenado: PASS — HTTP 409 AP-CU149-06, ordenes nuevas 0, billetera igual True
==> publicidad apagada: PASS — HTTP 503 AP-CU148-02, ordenes nuevas 0
==> libre: PASS — HTTP 201 None, ordenes nuevas 1
RESUMEN: 5 PASS, 0 FAIL
```

## Cómo se armó la pila (todo desechable y sintético)
- Solo en el contenedor de nucleo, por línea de comandos: `SOCIOS_RETIROS_HABILITADOS=true`, `SOCIOS_RETIROS_DICTAMEN_L11=true`
  y `SOCIOS_RETIROS_ENFRIAMIENTO=PT0S`. Ningún archivo del repo ni compose cambió.
- Sembrado a mano en la base desechable: claves y segundo factor de las cuentas de prueba, dos operadores, la marca de freno
  (no pasó por el cribado) y un documento solo de dígitos para el socio de demostración.
- El pago de la recarga es el doble de prueba; el banco sigue apagado.

## No cubierto
- Con publicidad apagada el rechazo lo dio el control de acceso al negocio (`AP-CU148-02`), antes de preguntar por el freno.
  "Sin respuesta sobre el freno no sale" sigue cubierto solo por las pruebas contra el doble.
- El freno que llega con un retiro ya pedido y el envío al banco: solo por pruebas de nucleo.
- El cribado real que produce la marca, las pantallas y el cuadre contable del retiro aceptado.

## Desvíos del plan
Se agregó el enfriamiento en cero para no esperar 72 horas. Las corridas previas sobre la misma base fallaron por el guion
(importe del pago, documento del socio, marca que quedaba puesta); la evidencia es de una sola corrida limpia.

## Riesgos residuales
El socio de demostración de desarrollo tiene un documento con letras, y la cuenta de cobro exige solo dígitos: en desarrollo
no se puede registrar su cuenta sin cambiarlo.

## Decisiones y ambigüedades
- **Quien coordina:** pidió rama nueva `claude/f1-erp-octava-20261227`; el permiso de subida es solo a `claude/f1-cierre-erp-20261227`.
