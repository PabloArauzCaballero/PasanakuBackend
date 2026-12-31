> **AVANCE: 4 / 5 — 80,0 %.**

# Reporte — Volver a enviar una entrega cuya orden fue rechazada

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-reenviar-entrega-20261231` (desde 445c56277c)
- Peldaño: `TESTED` para lo que hace hoy el servidor (pruebas dirigidas). El botón no existe.

## Qué hace hoy el servidor
- **Nadie puede volver a enviar una entrega rechazada.** `emitirOrdenDesembolso` responde 410 desde el contrato 4.2.0
  (`web/DesembolsosController.java:147-156`). El único emisor es el sistema (`aplicacion/DesembolsoAutomatico.java:144-154`), con la
  clave fija `desembolso-auto-<periodo>`: tras un rechazo devuelve la orden vieja. La plata queda en el pozo y la entrega en
  `AUTORIZADA`.
- **El doble pago no es alcanzable hoy; aparece en cuanto se abra cualquier reenvío.** Probado contra el caso de uso (la puerta HTTP está cerrada):

| Cuándo llega la confirmación tardía de la orden rechazada | Qué pasa | Asientos propuestos al mayor |
|---|---|---|
| Antes de reenviar | Incidencia CRÍTICA; la orden nueva se rechaza con 409 AP-CU28-22 (`CondicionesDeEmision.java:75`) | Ninguno. Si el banco pagó, esa salida no está asentada |
| Después de reenviar | Incidencia CRÍTICA sobre la vieja (`PagoSobreOrdenCerrada.java:126`); la nueva se acredita igual: dos referencias de pago, entrega `ENTREGADA` | Uno solo, el de la nueva: debe `POZO_GRUPO` = haber `DESEMBOLSO_CONFIRMADO` = neto. La primera salida no está asentada |

## Pregunta para el dueño
**Cuando el banco rechaza una entrega, ¿cómo se vuelve a enviar?**

| Opción | Qué implica | Qué habría que tocar |
|---|---|---|
| A. Seguir sin reenvío | La entrega queda trabada y hay que resolverla a mano; el aviso al beneficiario promete algo que no se puede hacer | Nada en el servidor; cambiar el texto del aviso y de la app |
| **B. Reenvío con constancia del proveedor y dos personas (recomendada)** | Una persona pide, otra aprueba con segundo factor, y solo si el proveedor dejó constancia de que la orden anterior no se pagó ni se va a pagar | Ver abajo |
| C. Reenvío por una persona con advertencia | Rápido; el doble pago queda librado a que la persona lo haya averiguado | Operación nueva en `openapi/entregas.yaml` y en el controlador |
| D. Reenvío tras un plazo de espera | Baja la probabilidad, no la elimina: el proveedor puede confirmar después del plazo | C + condición de plazo en `CondicionesDeEmision.java:75`; el plazo lo tiene que dar el proveedor |

Para B:
1. Contrato: operación nueva (versión menor) de pedir y aprobar el reenvío; `emitirOrdenDesembolso` sigue en 410
   (`web/DesembolsosController.java:147-156`).
2. Emisión: entrada nueva junto a `aplicacion/CU28EmitirDesembolso.java:105-127`, con clave de idempotencia propia por aprobación
   (la clave fija del sistema no se toca).
3. Condición nueva junto a `aplicacion/CondicionesDeEmision.java:75`: cada orden `RECHAZADA` de la entrega tiene constancia.
4. Dos personas: hay que construirlas. La única separación actual es «quien autorizó no emite»
   (`CondicionesDeEmision.java:62-69`) y aquí autorizó el sistema: hoy bastaría una sola persona.
5. Constancia: puerto nuevo de consulta junto a `dominio/puertos/CancelacionDeDesembolso.java:14-16`, y columnas en
   `orden_desembolso` (por el modelo, no DDL a mano).
6. Confirmación que igual llegue tarde: decidir si la orden nueva se retiene mientras no se acredite
   (`CU28EmitirDesembolso.java:159-188`). La nueva ya habrá salido al banco: retener no la deshace.
7. Contabilidad (pregunta aparte): qué asiento lleva un pago informado sobre una orden rechazada. Hoy ninguno.

**¿Se puede consultar el estado de una orden al proveedor?** No hay proveedor real contratado (solo
`ProveedorDeDesembolsoSimulado`). El puerto `dominio/puertos/ProveedorDeDesembolso.java:14-23` solo interpreta avisos firmados: no
hay consulta y no usamos ninguna. Lo único saliente es `CancelacionDeDesembolso.cancelar`, hoy sin integración
(`infraestructura/CancelacionSinProveedor.java:14`, contesta `DESCONOCIDA`). Que el proveedor real ofrezca consulta es un
requisito a pedirle al contratarlo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los dos órdenes de la confirmación tardía, con sus asientos | `./gradlew :servicios:entregas:integrationTest --tests '*CU28ConfirmacionTardiaTrasReenviarTest' --tests '*CU28PagoSobreOrdenCerradaTest'` | PASS: 2/2 y 5/5 (BUILD SUCCESSFUL) |
| H1.S1.M2 | El aviso `ENTREGA_NO_ENVIADA` ya no dice que se envía solo | `python3 scripts/generar_semillas.py` | Cambian solo los tres avisos |
| H1.S1.M5 | Versión 2 vigente y versión 1 cerrada con su texto original; la segunda corrida no cambia nada | `evidencia/semilla-v2.txt` | PASS; base limpia: humo 203/203 |
| H1.S1.M4 | Pregunta lista | este reporte | — |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 — botón «Volver a enviar» | BLOQUEADO (DECISION_REQUIRED) | La respuesta del dueño y, con ella, una operación nueva en el servidor |

## Evidencia
- `evidencia/confirmacion-tardia.txt`
- `evidencia/semilla-v2.txt`

## No cubierto
CI, TEST, teléfono. Las pruebas usan el proveedor simulado. No se probó el asiento en `nucleo-financiero`: se comprobó la propuesta
que sale de `entregas`.

## Desvíos del plan
La primera redacción se había cambiado sobre la versión 1 y además pasaba los 300 caracteres de la bandeja (320); la prueba de
`notificaciones` lo detectó. La versión 2 entra en 298. La prueba de la confirmación tardía armaba una consulta concatenando texto y
ponía en rojo `verificar_seguridad.py`; corregida.

El pedido original era poner el botón llamando a `emitirOrdenDesembolso`; esa operación está retirada y se decidió no poner botón.

## Riesgos residuales
El texto al beneficiario («nuestro equipo tiene que volver a enviar tu entrega») describe un paso que hoy no tiene operación.

## Decisiones y ambigüedades
Regla del reenvío: dueño del producto. Asiento del pago no acreditado: Contabilidad.
