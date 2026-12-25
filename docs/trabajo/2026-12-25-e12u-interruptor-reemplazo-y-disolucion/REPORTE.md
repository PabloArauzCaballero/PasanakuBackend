# Reporte — Disolver, reemplazar y traspasar un cupo, apagados por defecto (condición 185)

> **AVANCE: 13 / 13 — 100,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h24`, sobre `319bbf1a0`
- Peldaño: servidor `TESTED` contra PostgreSQL real; app `TESTED` contra respuestas simuladas. Sin recorrer en TEST.

## Qué cambia

Sin cargar ninguna variable, estos pedidos se rechazan con 422 y «Todavía no está disponible…». No cambian ninguna fila ni emiten eventos.

| Pedido | Código | Variable |
|---|---|---|
| Proponer, aprobar o ejecutar un reemplazo por mora | AP-CU66-09 | `REEMPLAZO_Y_DISOLUCION_HABILITADO` (`garantia`) |
| Iniciar o cerrar una disolución | AP-CU67-07 | la misma |
| Proponer o votar una disolución | AP-CU63-07 | la misma (`grupos`) |
| Proponer o votar un traspaso de cupo | AP-CU63-09 | `TRASPASO_DE_CUPO_HABILITADO` (`grupos`) |
| Ejecutar un traspaso | AP-CU64-08 | la misma |

Un acuerdo de disolución ya aprobado que llegue por Kafka no disuelve: queda en la cola muerta, para no perder lo votado.

Lo ya iniciado se lee y se cancela aunque esté apagado:
- `GET /garantia/grupos/{grupoId}/reemplazo-y-disolucion`
- `POST /garantia/reemplazos/{id}/cancelacion`
- `POST /garantia/disoluciones/{id}/cancelacion`
- `POST /acuerdos/{id}/cancelacion`

Los tres primeros son de quien administra el grupo. La votación la cancela quien la propuso o quien administra.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1 | `garantia` rechaza y cancela | `:servicios:garantia:check integrationTest` | PASS, 571 pruebas |
| H1.S2 | `grupos` y la app | `:servicios:grupos:check integrationTest`; `flutter test` | PASS, 839 pruebas; app, ver evidencia |
| H1.S3 | Variables, esquema, controles y arranque | ver [evidencia](./evidencia/salidas.txt) | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna de este plan. Fuera de él: 64-B (que el reemplazo cambie al titular y la disolución pague) y 187 (lo que falta para prender el traspaso).

## Evidencia
[evidencia/salidas.txt](./evidencia/salidas.txt)

- Seguridad: la amenaza es que quien administra un grupo dispare un reparto que no paga. Lo frena el servidor (`InterruptorDeReemplazoYDisolucion`, `InterruptoresDeGrupos`). `LoIniciadoWebTest` prueba 401, 403 y 404 para las rutas nuevas de `garantia`, y `AcuerdosListadoWebTest` 401 y 403 para la de `grupos`.
- Dinero: no se genera ningún asiento. Cancelar no devuelve nada porque calcular no movió nada.
- App completa después de la revisión de R2: 2807 pruebas en verde. Seis imágenes de referencia de `h10_grupos_detalle` se regeneraron y se miraron una por una: solo cambia la tarjeta «Traspasar mi cupo».
- Capturas de la app: 12, en 320, 412 y 834 de ancho, claro y oscuro, miradas. No desborda. La letra de prueba sale como bloques, así que el texto se comprobó con las pruebas y no con la imagen. No se publicaron.

## No cubierto
- El servidor de TEST, los servicios juntos y Kafka con un acuerdo real.
- Cancelar desde una pantalla: hoy solo se puede por la API.
- Los recorridos en teléfono de la app y los del backoffice.

## Desvíos del plan
Se sumó el traspaso por decisión de la orquestadora.

## Riesgos residuales
- Quien administra puede cancelar una votación ajena, también con votos puestos. Es la condición 195 (PRODUCCIÓN), requisito para encender: solo la cancela quien la propuso y mientras no tenga votos.
- Encendido, quien administra puede iniciar una disolución sin votación. La orquestadora pidió que `garantia` exija el acuerdo votado; no entra acá porque `garantia` no guarda los acuerdos y tendría que preguntárselos a `grupos`. Va con la 64-B, antes de encender.
- Un acuerdo de disolución aprobado y detenido en la cola muerta no se cancela desde `grupos`: no hay que reenviarlo sin revisar el grupo.
- Los eventos nuevos `garantia.reemplazo_cancelado` y `garantia.disolucion_cancelada` no tienen oyente. Cuando se una #1114 hay que sumarlos a `eventos-sin-oyente.json`.

## Decisiones y ambigüedades
- Un reemplazo cancelado queda `FALLIDO`, el estado que ya existía. Disolución y votación suman `CANCELADA` y `CANCELADO`.
- Una disolución cancelada se puede volver a pedir; reusa la misma fila, porque el modelo admite una por grupo.
- Se quitaron de la app dos frases que mandaban a traspasar el cupo (tienda vacía y baja de la cuenta).
