# Puesta al día de las diligencias aprobadas

Hasta la condición 106, aprobar «Aumentá tu límite» no cambiaba el nivel de la billetera. Lo aprobado desde el despliegue llega solo. Lo aprobado antes se alcanza así, una vez por entorno.

## Orden
1. Aplicar el esquema (columna `cuenta_billetera.nivel_desde`).
2. Desplegar `nucleo-financiero`: ya escucha `cumplimiento.diligencia_elevada`.
3. Desplegar `cumplimiento`.
4. Contar cuántas quedaron atrás (abajo).
5. Arrancar `cumplimiento` con `DILIGENCIAS_REPUBLICAR_AL_ARRANCAR=true`. El log dice cuántas publicó y cuántas quedaron para resolver a mano.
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

**Está bien** cuando `con_decision` más las que quedaron para resolver a mano suman lo mismo que la primera consulta. Si falta alguna, la persona no tiene billetera abierta, o su aviso está en la cola muerta (`reproceso-cola-muerta.md`).

## Las que resuelve Cumplimiento a mano
No se eleva sola a quien, después de aprobada, tiene un caso abierto, otra diligencia sin aprobar o se declaró PEP. La lista sale de esta consulta, **solo para Cumplimiento**: que alguien tenga un caso abierto no se comparte ni se le avisa.

```sql
SELECT d.id AS diligencia_id, d.usuario_id, d.tipo, d.completada_en,
       EXISTS (SELECT 1 FROM cumplimiento.caso_investigacion_lft x
                WHERE x.usuario_id = d.usuario_id AND x.cerrado_en IS NULL) AS caso_abierto,
       EXISTS (SELECT 1 FROM cumplimiento.debida_diligencia x
                WHERE x.usuario_id = d.usuario_id AND x.id <> d.id AND x.estado <> 'COMPLETA'
                  AND x.iniciada_en >= d.iniciada_en) AS otra_sin_aprobar,
       EXISTS (SELECT 1 FROM cumplimiento.declaracion_pep x
                WHERE x.usuario_id = d.usuario_id AND x.es_pep AND x.declarada_en > d.completada_en
                  AND (x.hasta IS NULL OR x.hasta >= current_date)) AS pep_despues
  FROM (SELECT DISTINCT ON (usuario_id) * FROM cumplimiento.debida_diligencia
         WHERE estado = 'COMPLETA' AND completada_en IS NOT NULL AND tipo <> 'CONTINUA'
         ORDER BY usuario_id, completada_en DESC, id) d
 ORDER BY caso_abierto DESC, otra_sin_aprobar DESC, pep_despues DESC, d.completada_en;
```

Las tres últimas columnas en falso son las que se publican solas. Resuelto el motivo, la próxima corrida la incluye.

## Volver atrás
No hace falta deshacer datos: los niveles son los que Cumplimiento aprobó. Una versión anterior de `nucleo-financiero` ignora la columna nueva. Cada cambio quedó en `comun.bitacora_evento` (`entidad = 'cuenta_billetera'`, `accion = 'CAMBIO_ESTADO'`) con el nivel anterior y el nuevo.
