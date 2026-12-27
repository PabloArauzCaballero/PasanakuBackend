# Cargar o corregir los precios de una versión en preaviso

Publicar una versión nueva (CU-34) copia los precios de la anterior y la deja avisada. Desde el aviso no se edita: lo que entra en vigencia es
lo que se avisó (R-TAR-02, R-TAR-08). La pantalla todavía no carga precios, así que se hace con estos pasos, con el rol dueño de la base y
con el acta que los aprueba.

1. Volver la versión a `BORRADOR`. Pierde su aviso y deja de correr el plazo.
2. Cambiar los conceptos y los tramos. Un escalonado cubre todos los importes: el «hasta» de un tramo no se incluye y es el «desde» del que sigue.
3. Mirar qué va a pasar: si `sube` da `t`, la versión tiene que ser `INCREMENTO` o `NUEVO_CONCEPTO`, con sus días de preaviso.
4. Avisar otra vez a las personas, con los precios nuevos, y recién entonces anotar el aviso y volver a `EN_PREAVISO`. El plazo arranca de nuevo.
5. Cumplido el plazo, «Poner en vigencia» en el backoffice.

```sql
BEGIN;
-- 1
UPDATE catalogo.tarifario SET estado = 'BORRADOR' WHERE codigo = 'GENERAL' AND version = :version AND estado = 'EN_PREAVISO';
-- 2 · los UPDATE o INSERT de tarifas.concepto_tarifa y tarifas.regla_tarifa que dice el acta
-- 3
SELECT tarifas.fn_tar_sube_precio(tarifas.fn_tar_foto(rige.id), tarifas.fn_tar_foto(nueva.id), now()) AS sube,
       ARRAY(SELECT h.codigo FROM tarifas.fn_tar_sin_precio(tarifas.fn_tar_foto(rige.id), tarifas.fn_tar_foto(nueva.id), now()) AS p (hecho)
              JOIN tarifas.catalogo_hecho_generador h ON h.id = p.hecho) AS pierde
  FROM catalogo.tarifario rige JOIN catalogo.tarifario nueva USING (codigo)
 WHERE codigo = 'GENERAL' AND rige.estado = 'VIGENTE' AND nueva.version = :version;
-- 4
UPDATE tarifas.cambio_tarifario SET fecha_aviso = now()
 WHERE tarifario_nuevo_id = (SELECT id FROM catalogo.tarifario WHERE codigo = 'GENERAL' AND version = :version);
UPDATE catalogo.tarifario SET estado = 'EN_PREAVISO' WHERE codigo = 'GENERAL' AND version = :version AND estado = 'BORRADOR';
COMMIT;
```

`pierde` tiene que salir vacío: lo que hoy se cotiza y en la versión nueva no tiene precio se rechazaría (AP-CU34-08).
