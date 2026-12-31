# Reporte — dev en verde

> **AVANCE: 2 / 2 — 100 %.**

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-dev-verde-20261230`
- Peldaño: `TESTED` en la Mac. La CI de la rama no corrió todavía.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | R-AUD-01 espera 126 tablas selladas | `aplicar.sql` + `prueba_humo.sql` + `scripts/ci/revisar_humo.py`, base vacía y base con semillas | `203 OK de 203 declaradas · 0 problemas`, en las dos |
| H1.S1.M2 | `guardar` corta en un plazo único | `:plataforma:comun-archivos:test` | en verde; la prueba nueva daba 8,08 s con el código anterior |

## A medias
ninguna

## Pendiente
ninguna

## Las dos tablas nuevas
`identidad.revision_de_acceso` (E13: lo revisado no se reescribe) y `publicidad.declaracion_sin_vinculo` (condición 190: la constancia
de por qué se dejó firmar). Las dos están en `APPEND_ONLY` y selladas como las demás: disparador `BEFORE DELETE OR UPDATE` con
`fn_aud_bloquear_mutacion()`, habilitado; el rol de su servicio tiene `INSERT` y no tiene `UPDATE`, `DELETE` ni `TRUNCATE`.

Al unir `dev` (#1275) la cifra es **127**: se sumó `garantia.paso_de_partida` (R-GAR-34), ya contada allí. Las corridas de
abajo con 126 son anteriores a esa unión.

## Cómo se actualiza la cifra (para quien agregue una tabla sellada)
1. Agregar la tabla a `APPEND_ONLY` en `scripts/modelo.py` y correr `scripts/regenerar.sh`.
2. En `sql/50_verificacion/prueba_humo.sql`, subir el número de R-AUD-01 (aparece tres veces) y anotar en el comentario qué tabla es.
3. Correr la prueba de humo sobre una base nueva. La cifra correcta es `len(modelo.APPEND_ONLY)`.

La cifra se escribe a mano a propósito, y ningún control local rápido la compara con el modelo: por eso se descubre recién en la CI.
Un verificador que las compare lo evitaría; no se agregó en esta rama.

## El plazo del almacén
- El cliente se arma en el constructor, fuera de la medición. La primera carga de sus clases ocurre dentro de la medición y **antes**
  de que empiece el plazo del pedido: en la Mac, 114 ms hasta que llega el primer pedido; en la segunda vuelta, 2 ms.
- Además, el primer guardado de un proceso son **dos** pedidos (ubicación del bucket y subida) y cada uno tenía su propio plazo de
  5 s. Con la ubicación lenta y la subida muda, guardar tardaba 8,08 s.
- Arreglo (`SubidaConPlazo`): `guardar` usa el cliente asíncrono con un plazo que empieza antes de armar el pedido. No cambian el
  plazo ni lo que exigen las pruebas, y no hay reintentos.
- Corrección de la revisión: esperar con plazo y abandonar no alcanzaba, porque el pedido seguía vivo o en cola reteniendo los bytes
  cuando el lugar en memoria ya estaba libre. Ahora el cliente de guardado no tiene cola (cuántos hay a la vez lo acota quien sube),
  ningún pedido sale vencido el plazo, al vencer se cancelan los que están en curso y `guardar` no vuelve hasta que la subida termina.
  El aviso de descartar las partes sí sale, con 500 ms de tope. Verificado contra OkHttp 5.1.0 y MinIO 8.6.0, las versiones resueltas.
- Con la CPU cargada (10 núcleos, 20 procesos `yes`, carga hasta 41): con el arreglo, 5 de 5 vueltas en verde; con el código
  anterior, la prueba nueva en rojo las 5 (8,07 s).

## Evidencia
```text
aplicar.sql + prueba_humo.sql, base vacía:     203 OK de 203 declaradas · 0 problemas
con semillas mínimas y de dev (dos veces):     203 OK de 203 declaradas · 0 problemas
AlmacenColgadoTest, código anterior:           8.084406208S  (esperado < 6 s)
AlmacenColgadoTest, con el arreglo:            2 de 2 en verde
conversaciones, pruebas con MinIO real:        31 pruebas, 0 fallas
conversaciones:integrationTest entera:         285 pruebas, 1 falla (CU161, zona horaria; ver riesgos)
CU161RespuestasGuardadasTest con TZ=UTC:       en verde
erp, identidad, kyc (test, integrationTest, testBarrido; TZ=UTC): 453 + 387 + 137 pruebas, 0 fallas
comun-archivos:test con la cancelación:        en verde
AlmacenColgadoTest con el adaptador de c52b3fcaf8:  3 en rojo (quedan 1, 1 y 5 pedidos vivos)
AlmacenColgadoTest sin rechazo ni cancelación:      3 en rojo
conversaciones:test y testBarrido:             en verde
scripts/verificar_*.py:                        ninguno falla
```

## No cubierto
- **No reproduje en la Mac los 6,033 s de la CI**: la prueba original pasaba con el código anterior, también con carga. El arreglo
  cubre ese tramo porque el plazo empieza antes; la confirmación es la CI.
- El resto de los pasos de los dos trabajos de la CI (guarda de producción, cuentas de dev, canales).
- La suite de `publicidad` (no usa este adaptador para guardar).

## Desvíos del plan
ninguno

## Riesgos residuales
- Un almacén que guardó y cuya respuesta no llegó a tiempo deja un objeto sin referencia; ya era así.
- Si el aviso de descartar las partes no llega en 500 ms, las partes quedan incompletas hasta que el almacén las limpie.
- Con varios primeros guardados a la vez, la pregunta de ubicación (compartida) se cancela recién cuando vencieron todos; el que
  venció antes puede esperar hasta que ese pedido corte solo.
- `publicidad` no usa este camino: guarda con su propio `AlmacenDelSocioPorMinio` (cliente síncrono con tope por pedido). No abandona
  pedidos, pero su plazo es por pedido y no por guardado. No se tocó.
- Anotado, no tocado: `CU161RespuestasGuardadasTest` (conversaciones) depende de la zona horaria de la máquina: en la Mac (-04:00) compara `13:00Z` con
  `09:00-04:00` y falla; con `TZ=UTC`, como la CI, pasa. No se tocó.
- Otras cifras del repositorio están viejas y no las usa ningún control: `README.md` habla de 165 comprobaciones de humo (son 203), y
  `scripts/generar_boveda.py` tiene su propia lista de tablas de solo agregar, con 54 de las 126.

## Decisiones y ambigüedades
- El arreglo es en el adaptador y no fija la región del almacén, para no suponer cuál usa el despliegue.
