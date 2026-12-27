# Transferencias viejas a un grupo, sin cuota

Hasta `nucleo-financiero` 3.1.0 se podía transferir saldo a un grupo. Esa plata entraba al pozo **sin imputarse a la cuota de
nadie**: quien la mandó podía creer que había pagado y seguir debiendo. Desde 3.1.0 se rechaza (`AP-CU12-24`).

Las que ya se hicieron **no se tocan solas**. Se listan para que Tesorería las resuelva una por una.

## Consulta (solo lectura)

Se corre con un rol que solo lee, dentro de una transacción de solo lectura. Devuelve identificadores, importe y fecha; no trae
nombres, teléfonos ni documentos. El resultado se entrega a Tesorería por el canal interno, no por un chat ni un PR.

```sql
BEGIN TRANSACTION READ ONLY;
SELECT t.id                       AS transferencia_id,
       t.transaccion_id,
       d.grupo_id,
       d.tipo                     AS billetera_que_recibio,
       t.cuenta_billetera_origen_id,
       t.obligacion_id            AS cuota_que_decia_pagar,
       t.monto,
       t.moneda,
       t.estado,
       t.ejecutada_en
  FROM nucleo_financiero.transferencia_p2p t
  JOIN nucleo_financiero.cuenta_billetera d ON d.id = t.cuenta_billetera_destino_id
 WHERE d.grupo_id IS NOT NULL
 ORDER BY t.ejecutada_en, t.id;
ROLLBACK;
```

- `cuota_que_decia_pagar` con valor: la persona dijo qué cuota pagaba y esa cuota **no** se descontó.
- `cuota_que_decia_pagar` vacío: la plata entró al pozo sin decir para qué.
- **Cero filas**: no hay nada que resolver. Si el rol no puede ver las filas, el resultado también es cero: antes de creerlo,
  comprobar con el mismo rol que `SELECT count(*) FROM nucleo_financiero.transferencia_p2p` no da cero habiendo transferencias.

## Qué se hace con cada una

Lo decide Tesorería con la persona: devolver el importe o darle el uso que quiso darle. Se hace con un contra-asiento o una
operación registrada, con dos personas; **nunca** con un `UPDATE` sobre la transferencia, el libro ni la cuota (regla 91.1.3).
