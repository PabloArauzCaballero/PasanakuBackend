# ALR-86 · Fondos de garantía de grupo que necesitan atención

Regla: `despliegue/alertas/reglas.yml` (`ALR-86`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Solo puede dispararse con el modelo A encendido (`MODELO_A_HABILITADO=true`).

## Síntomas

- `SIN_SALDO_PARA_CUBRIR`: una cuota impaga no se cubrió porque el fondo no alcanza. La entrega del turno sigue esperando esa cuota.
- `BAJO_EL_UMBRAL`: el fondo quedó por debajo del mínimo de solvencia.
- `CIERRE_FRENADO`: el ciclo terminó y el fondo no se devolvió. Una tarea lo reintenta cada hora.

- `PARTIDA_A_ACLARAR`: entró plata sin deuda que abonar o a un fondo ya cerrado. Está en la billetera del fondo
  (`PARTIDA_EN_FONDO`) o en el pozo (`PARTIDA_EN_POZO`). Todavía no hay operación para resolverla: la alarma sigue hasta
  que se decida a quién devolverla.

## Diagnóstico

```sql
SELECT motivo, cuantos, desde FROM aportes.fn_ops_fondos_de_grupo_con_problema();
```

Para un cierre frenado: recargos por repartir en el fondo, `garantia.devolucion_sin_saldo` sin resolver (ALR-13) o diferencia
entre el libro y el saldo del fondo (el registro del servicio `garantia` dice cuál).

## Acciones seguras

- Recargos por repartir: completar el reparto con sus dos firmas. El cierre sale solo en la siguiente vuelta.
- **No** editar saldos ni borrar registros.

## Recuperación

- La alarma se apaga cuando el fondo cubre la cuota, vuelve sobre el umbral o se cierra.

## Validación

- La consulta de arriba no devuelve filas.

## Escalamiento

- Si la diferencia es entre el libro y el fondo, el mismo día a Contabilidad.
