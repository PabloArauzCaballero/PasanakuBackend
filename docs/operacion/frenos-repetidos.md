# `aplicar.sql` se detiene por frenos repetidos

Una votación se frena una sola vez ([[CU-63 Proponer y votar un acuerdo]]), y desde la séptima tanda la base lo asegura con
`uq_freno_acuerdo_acuerdo_id`. Si una votación tiene más de un freno guardado, ese índice no se puede crear.

## Cómo se ve

```
ERROR:  could not create unique index "uq_freno_acuerdo_acuerdo_id"
DETAIL:  Key (acuerdo_id)=(…) is duplicated.
```

`aplicar.sql` es una sola transacción: **no quedó nada a medias**. La base sigue como estaba y la versión que corre sigue andando. No hay que
restaurar nada, ni volver a correrlo hasta corregir los datos.

## Qué no hacer

- Borrar el índice de `sql/30_indices/02_grupos_turnos.sql`, o crear la base sin él.
- Correr `aplicar.sql` por partes para saltearlo.
- Borrar a mano una fila de `grupos.freno_acuerdo`: la tabla es de solo agregar, y lo que se quita tiene que quedar guardado.

## Pasos

Los hacen **dos personas**: una corre y la otra mira la salida antes de confirmar.

1. **Detener el despliegue.** Los servicios nuevos no salen hasta que `aplicar.sql` termine bien.
2. **Ver cuántos hay.** Solo lee:
   ```bash
   psql -X -v ON_ERROR_STOP=1 -f docs/operacion/votaciones-repetidas.sql
   ```
   Las filas `FRENO_REPETIDO` son las votaciones con más de un freno.
3. **Respaldo** de la base, y comprobar que se puede leer (`backup-recovery.md`).
4. **Ensayo.** Con el rol dueño de la base. Muestra qué freno queda y cuáles se quitan, y deshace todo:
   ```bash
   psql -X -v evidencia=/ruta/frenos-quitados.txt -f docs/operacion/frenos-repetidos.sql
   ```
   Queda el **primero** de cada votación: es el que la detuvo. Los demás no cambiaron nada en el grupo.
5. **Mirar la columna `votacion`.** Si alguna no dice `CANCELADO`, parar acá: no es un simple repetido y lo revisa quien mantiene grupos.
6. **Corregir**, con el mismo comando y `-v confirmar=si`. Con cualquier otro valor no corre.
7. **Volver a correr** `votaciones-repetidas.sql` (sin filas `FRENO_REPETIDO`) y `aplicar.sql`.
8. **Dejar constancia**: quiénes, cuándo, cuántos, y el archivo de evidencia. Ese archivo tiene el motivo que escribió una persona: va con el
   acta, con acceso cerrado, y no se pega en un ticket ni en el repositorio.

La tabla vuelve a quedar sellada en la misma transacción. Si algo falla, no se guarda nada.

## Si aparecen de nuevo

Con el índice puesto no puede pasar. Si pasa, falta el índice: revisar que `aplicar.sql` haya terminado bien en esa base.
