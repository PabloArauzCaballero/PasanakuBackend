# Revisión de los arreglos M9 a M13 (commit `a8bddc1030`)

Revisó: la sesión del lote plata-hecha (2026-12-30), que no escribió esos cambios. Lectura del diff y pruebas de `auditoria` en verde.

**Veredicto: sirve para dev y test.** No cambia el veredicto anterior sobre producción.

| Arreglo | Qué se miró | Resultado |
|---|---|---|
| M9 | El interruptor corta antes de abrir el contexto de datos (`AtenderDerechosDeDatos.confirmarBorrado`) y nace en `false` | bien |
| M10 | El texto de la app ya no promete un momento | bien |
| M11 | Contrato 3.0.0 y verificadores | bien |
| M12 | El rastro de descarte y de carga ajena va en la misma transacción | bien |
| M13 | El borrado repetido se traduce a `AP-CU07-09` | bien; depende del nombre del índice `uq_proceso_anonimizacion_usuario_id` |

Observación menor, sin arreglar: con el interruptor apagado y una propuesta ya firmada, el mensaje de `AP-CU07-08` dice que se
puede contestar o rechazar, pero `responder` lo rechaza mientras la propuesta exista: primero otra persona tiene que descartarla.
