# Cargar o corregir los precios de una versión en preaviso

Publicar una versión nueva (CU-34) copia los precios de la anterior y la deja avisada. Desde el aviso no se edita: lo que entra en vigencia es
lo que se avisó (R-TAR-02, R-TAR-08). La pantalla todavía no carga precios, así que se hace con `corregir-tarifario-en-preaviso.sql`, con el
rol dueño de la base y con el acta que los aprueba.

## Antes
1. El comité aprueba los precios y queda su acta.
2. Se publica el documento nuevo y se calcula su huella: `sha256sum tarifario.pdf`.
3. Se escribe el archivo de cambios con los precios del acta. La versión es `:'nueva'`:

```sql
UPDATE tarifas.concepto_tarifa SET metodo_calculo = 'FIJO', valor_fijo = 1.50 WHERE tarifario_id = :'nueva' AND codigo = 'COM_RETIRO';
```

El archivo no lleva `COMMIT` ni `ROLLBACK`: el instructivo ya abre y cierra la transacción, y con uno de esos corta sin guardar nada. Un `BEGIN`
solo da un aviso y no cambia nada: tampoco hace falta.

Un escalonado cubre todos los importes: el «hasta» de un tramo no se incluye y es el «desde» del que sigue.

## El ensayo y el cambio
```bash
psql -X -v version=2 -v cambios=/ruta/cambios.sql -v tipo=INCREMENTO -v dias=30 \
     -v acta=ACTA-2027-04 -v url=https://… -v hash=<huella> -v canal=CORREO -v notificados=0 \
     -f docs/operacion/corregir-tarifario-en-preaviso.sql
```

Así muestra los precios que quedarían y deshace todo. Si está bien, se avisa a las personas con esos precios y se corre lo mismo con
`-v confirmar=si`: el plazo empieza en ese momento. Con cualquier otro valor de `confirmar` no corre.

| Dato | Qué va |
|---|---|
| `tipo` y `dias` | `INCREMENTO` o `NUEVO_CONCEPTO`, de 1 a 90 días. `REDUCCION` o `ELIMINACION`, 0. Así se cambian los que se eligieron al publicar |
| `acta`, `url`, `hash` | Los del documento nuevo. Reemplazan a los de la publicación |
| `canal`, `notificados` | Por dónde se avisó y a cuántas personas |
| `aprobado_por` | Opcional: el identificador de quien aprobó, si es otra persona |

Corta sin guardar nada si no hay una versión en preaviso o en borrador con ese número, si le falta un precio que hoy existe, si sube y va sin preaviso, o si
el tipo y los días no coinciden. El sistema no manda otro aviso por este cambio: lo manda quien lo hace.

## Si se edita a mano, sin el instructivo
La transacción empieza siempre tomando la versión. Así dos personas van de a una, y nadie la avisa ni la pone en vigencia en el medio:

```sql
BEGIN;
SELECT estado FROM catalogo.tarifario WHERE codigo = 'GENERAL' AND version = 2 FOR NO KEY UPDATE;
-- Recién acá los cambios de conceptos, tramos o aviso.
```

El instructivo ya lo hace en su primer paso.

## Después
Cumplido el plazo, «Poner en vigencia» en el backoffice. Los grupos que tienen la tarifa congelada siguen con la suya.
