# Arreglos de dinero y avisos · reporte

Rama `claude/f1-arreglos-dinero-20261227`, desde `33525f779c`. Va en la séptima tanda.

## Qué quedó

1. **Código por correo.** Se guarda con su propósito y la huella de su operación (`proposito_operacion`, `huella_operacion`), y sirve solo
   para ella. El de entrar es aparte.
   - Volver a la misma operación usa el código que ya llegó.
   - Otra operación recibe uno nuevo, que reemplaza al anterior.
   - Si pasó menos de un minuto, o se llegó al tope de correos, no sale otro: `AP-CU04-17` dice desde cuándo, y el anterior sigue
     sirviendo para la suya.
   - Los topes de correo no cambian. Tampoco qué operaciones piden código: pagar la cuota con saldo y comprar entre personas no lo piden.
   - La app ya mostraba esa espera. Ahora redondea la hora al minuto en que ya se puede pedir.
   - En los pedidos que no mandan los datos de la operación (cambio de cuenta y los de la versión 1), la operación es el propósito.
2. **Votaciones.** `uq_acuerdo_abierto` cubre las que están `ABIERTO`, y la propuesta repetida recibe `AP-CU63-02`.
3. **Freno.** `freno_acuerdo` tiene un índice único por votación (`uq_freno_acuerdo_acuerdo_id`, R-GRP-25).
4. **Documentos.** Cada pedido de una diligencia se avisa. El mismo mensaje repetido, una sola vez.
5. **Medidas de cuenta.** Si ya se leyó que la medida se decidió, se revocó o quedó firme, su apertura no se anuncia. Los dos mensajes
   vienen por temas distintos: si la apertura se lee primero, sale con su fecha y después sale la decisión.
6. **De quién es una cuota.** La consulta lee solo las cuotas de esa persona, con los índices que ya existían.

No se agregaron números `AP-*`, `R-*` ni `ALR-*`.

## Plan de la consulta del punto 6

PostgreSQL 16, con 50.000 cuotas y 50.000 órdenes de cobro de prueba.

| | Antes | Después |
| --- | --- | --- |
| Lectura | tres recorridos completos y un ordenamiento en disco | índices `pk_obligacion_aporte`, `ix_obligacion_aporte_participante_id` e `ix_orden_cobro_obligacion_id` |
| Bloques | 3.761 | 21 |
| Tiempo | 60,3 ms | 0,1 ms |

## Despliegue

1. Correr `docs/operacion/votaciones-repetidas.sql` (solo lectura). Si trae `VOTACION_REPETIDA`, frenar la que sobra. Si trae
   `FRENO_REPETIDO`, no aplicar el esquema hasta mirarlo.
2. Aplicar el esquema. Se puede repetir. Con votaciones repetidas termina bien, avisa y no crea el índice: lo crea la próxima vez que se
   aplique sin repetidas.
3. Desplegar `identidad`, `grupos`, `notificaciones` y `aportes`, en cualquier orden. El esquema va siempre antes que `identidad`.

Las dos versiones de `identidad` pueden convivir. Un código pedido a una no sirve en la otra: la persona ve que pida uno nuevo
(`AP-CU04-04`). Lo mismo pasa con los códigos vivos al desplegar.

## Al juntar con la sexta tanda

`git merge-tree` contra `claude/f1-ensayo-sexta-20261227` (`41a1efb731`) da conflicto en tres archivos generados:
`sql/15_infra/columnas_agregadas.sql` (van los dos bloques), `scripts/metadata_enriquecida.json` y `catalogo-datos.json`. Se resuelven
con `python3 scripts/generar_ddl.py` y `bash scripts/regenerar.sh --rapido`.

## Pruebas

