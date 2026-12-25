> **AVANCE: 0 / 7 — 0,0 %.** (Una octava, `H1.S2.M2`, está `DESCARTADO` acá: va en su propia rama.)

# Reporte — Saber si una operación de plata se hizo, y que ya no se pueda hacer

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h48`, sobre `…-h46`
- Peldaño de evidencia alcanzado: `WRITTEN`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La marca no se edita ni se borra; con la clave cerrada no entra nada, ni escribiendo directo; cerrar y usar a la vez lo decide la base sola | `*CU11CerrarClave*` | SIN CORRER |
| H1.S1.M2 | Hecha, cerrada, en curso y ajena; el envío tardío da AP-CU00-05 y no mueve nada | `*CU11CerrarClave*` | SIN CORRER |
| H1.S1.M3 | Cerrar y retirar a la vez, veinte veces: nunca «cerrada» y hecha | `*CU11CerrarClave*` | SIN CORRER |
| H1.S1.M4 | El retiro de un negocio, con su permiso | `*CU149CerrarClave*` | SIN CORRER |
| H1.S2.M1 | El pago de una cuota | `*CU21CerrarClave*` | SIN CORRER |
| H1.S2.M3 | Los códigos 02, 03, 04 y 05, en el ADR-046 | `git grep AP-CU00-05` | SIN CORRER |
| H1.S2.M4 | Regresión de `nucleo-financiero`, `aportes`, `auditoria` y barrido | cinco corredores, `testBarrido` | SIN CORRER |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: que la app y el portal pregunten (E2, E9, E3) y traten el 05 como definitivo (E4).

## Dinero (regla 91.6)
Asientos, reversa y redondeo no cambian: cerrar no mueve plata. Idempotencia: la misma clave nunca termina cerrada y hecha; repetir el cierre contesta igual. Cuadre: no aplica.

## Seguridad (regla 90.6)
- Amenaza: averiguar o anular la operación de otra persona con su clave.
- Control: solo se mira y se cierra en lo propio; una clave ajena contesta como una que no existe. La marca guarda dos identificadores, sin importe ni destino.
- Prueba: la billetera ajena da 404, el negocio ajeno y la falta de permiso 403, y la operación del otro sigue como estaba.
- Riesgo residual: ninguno conocido.

## Evidencia
- `evidencia/pruebas.txt`.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Con la app, el portal, los servicios reales ni TEST.
- La compra: la resuelve E3 con su consulta.

## Desvíos del plan
- El plan dejaba la carrera en el candado que toma el servicio. Al releerlo, un camino que no lo tomara podía dejar una clave cerrada y hecha: ahora los disparadores toman el suyo.
- La marca se prueba dentro de `CU11CerrarClaveTest` y no en una clase aparte.

## Riesgos residuales
- Preguntar antes de los 60 segundos anula un pedido que estaba por entrar. No mueve plata: la persona lo pide de nuevo.
- Las marcas no se purgan. Se crean solo cuando un pedido no contestó.

## Decisiones y ambigüedades
- Ambigüedades: ninguna. Códigos y reglas los dio F1; el contrato se acordó con E2, E9 y E3.
