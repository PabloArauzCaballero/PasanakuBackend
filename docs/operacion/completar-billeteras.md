# Runbook — Completar billeteras de grupos con entregas o coberturas viejas

> Trabajo: `CompletarBilleteras.java`. Consulta: `despliegue/diagnosticos/grupos_con_billetera_distinta_del_mayor.sql`.

Hasta el 2026-12-25 la entrega y la cobertura del fondo escribían el mayor y no la billetera del grupo. Este trabajo escribe el
movimiento que falta, enlazado a su asiento. **Está apagado y mueve saldos que ya existen.**

## Antes de encenderlo
1. Desde la conexión de administración, correr la consulta, que solo lee, y guardar el resultado fuera del repositorio: tiene importes.

   ```bash
   psql -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/grupos_con_billetera_distinta_del_mayor.sql
   ```
2. **La parte 4 tiene que dar cero filas.** Lista los asientos `ENTREGA` y `COBERTURA` sin devolución que se repiten para el mismo
   `origen_tipo` y `origen_id`. Si sale alguno, no se enciende: lo mira Contabilidad, que corrige con un contra-asiento. El trabajo
   recorre asientos, y uno de más podría mover la plata de más.
3. Lo que salga en las partes 2 y 3 (sin saldo, o sin grupo) también es de Contabilidad: el trabajo no lo completa.
4. Con el visto escrito de Contabilidad, `COMPLETAR_BILLETERAS_HABILITADO=true` en `nucleo-financiero` y reiniciar.

## Después
Corre una vez por hora. Volver a correr la consulta: la parte 1 no tiene que mostrar nada como «explicado». Lo que quede distinto
tiene otra causa. Para detenerlo, volver la variable a `false`; lo ya escrito no se borra, se corrige con contra-asiento.
