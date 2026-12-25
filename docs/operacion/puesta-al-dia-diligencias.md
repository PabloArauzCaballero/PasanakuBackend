# Puesta al día de las diligencias aprobadas

Hasta la condición 106, aprobar «Aumentá tu límite» no cambiaba el nivel de la billetera. Lo aprobado desde el despliegue llega solo. Lo aprobado antes se alcanza así, una vez por entorno.

## Orden
1. Aplicar el esquema (columna `cuenta_billetera.nivel_desde`).
2. Desplegar `nucleo-financiero`: ya escucha `cumplimiento.diligencia_elevada`.
3. Desplegar `cumplimiento`.
4. Contar cuántas quedaron atrás (abajo).
5. Arrancar `cumplimiento` con `DILIGENCIAS_REPUBLICAR_AL_ARRANCAR=true`. El log dice cuántas publicó.
6. Contar de nuevo, y volver a dejar la variable en `false`.

Repetirlo no cambia nada: cada aviso lleva la fecha en que se decidió y una decisión que no es posterior a la aplicada se descarta. Si queda encendida, solo publica de más en cada arranque.

## Contar
Cada consulta va en la base de su dueño; no se cruzan (regla 98.1.1).

En `cumplimiento`, lo aprobado hoy por nivel:

```sql
SELECT tipo, count(*) FROM (
  SELECT DISTINCT ON (usuario_id) tipo FROM cumplimiento.debida_diligencia
   WHERE estado = 'COMPLETA' AND completada_en IS NOT NULL AND tipo <> 'CONTINUA'
   ORDER BY usuario_id, completada_en DESC, id) ultima
GROUP BY tipo ORDER BY tipo;
```

En `nucleo_financiero`, las billeteras de personas por nivel, y cuántas ya recibieron una decisión:

```sql
SELECT nivel_debida_diligencia, count(*) AS billeteras, count(nivel_desde) AS con_decision
  FROM nucleo_financiero.cuenta_billetera
 WHERE tipo = 'USUARIO' AND estado <> 'CERRADA'
 GROUP BY 1 ORDER BY 1;
```

**Está bien** cuando `con_decision` suma lo mismo que la primera consulta. Si falta alguna, la persona no tiene billetera abierta, o su aviso está en la cola muerta (`reproceso-cola-muerta.md`).

## Volver atrás
No hace falta deshacer datos: los niveles son los que Cumplimiento aprobó. Una versión anterior de `nucleo-financiero` ignora la columna nueva. Cada cambio quedó en `comun.bitacora_evento` (`entidad = 'cuenta_billetera'`, `accion = 'CAMBIO_ESTADO'`) con el nivel anterior y el nuevo.
