> **AVANCE: 7 / 7 — 100 %.**
>
> Actualizado el 2026-12-27: 17 pruebas de CerrarClave sin fallas; regresión de nucleo-financiero (2092), aportes (899), auditoria (518) y testBarrido sin fallas. El envío tardío responde AP-CU00-06 (AP-CU00-05 ya estaba tomado en dev). Las secciones de abajo describen el estado anterior; el detalle vigente está en [el reporte del cierre](../2026-12-27-cierre-ramas/REPORTE.md).

# Reporte — Saber si una operación de plata se hizo, y que ya no se pueda hacer

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h48`, sobre `…-h46`
- Peldaño de evidencia alcanzado: `WRITTEN`

## Completado
ninguna

## A medias
> **EN PAUSA desde el 2026-12-26, por decisión de la orquestadora (condición 194, PRODUCCIÓN).** Las siete microtareas quedan iguales: código y pruebas escritos, sin una sola corrida en verde.

- **Qué anda:** compilan los dos servicios y las pruebas de `aportes`. El esquema se aplicó dos veces sin errores.
- **Qué no anda:** en `aportes`, 6 de las 7 pruebas de `CU21CerrarClaveTest` fallan al limpiar: borran la cuota y la marca que la nombra no se puede borrar (`fk_clave_de_pago_cerrada_obligacion_id`). Es la limpieza de la prueba, no el comportamiento, que queda sin comprobar.
- **Qué falta exactamente:** que esa limpieza use una cuota nueva por prueba en lugar de borrar; compilar las pruebas de `nucleo-financiero` (se agregó el import que faltaba, sin volver a compilar); correr `*CU11CerrarClave*`, `*CU149CerrarClave*`, `*CU21CerrarClave*` y la regresión; y unir con la última corrida, porque la rama sale de `…-h46`.
- **Dónde quedó:** `claude/e1-dinero-servidor-20261225-h48`, sin PR.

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
