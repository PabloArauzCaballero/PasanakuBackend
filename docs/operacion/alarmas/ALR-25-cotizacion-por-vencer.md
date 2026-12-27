# ALR-25 · La cotización del Banco Central está por vencer

Regla: `despliegue/alertas/reglas.yml` (`ALR-25`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `TESORERIA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- La última cotización oficial tiene más de 3 días. A los 5 días `tarifas` deja de convertir y rechaza la operación.

## Diagnóstico

1. Ver la última cargada:

```sql
SELECT moneda_origen, moneda_destino, max(fecha) FROM catalogo.tipo_cambio WHERE fuente = 'BCB' GROUP BY 1, 2;
```

2. En los registros de `tarifas`, buscar «ALERTA D29»: dice si la página no contestó o si cambió de formato. La descarga corre a las 08:00 y a las 12:00 de La Paz.
3. Si las descargas terminan bien y la fecha no avanza, el Banco Central no publicó: puede ser un feriado largo.

## Acciones seguras

- Reintentar en el horario siguiente si la página no contestaba.
- **No** cargar a mano un valor que no salga de la página oficial.

## Recuperación

- Automática cuando entra una cotización nueva. Si cambió el formato de la página, hay que corregir la lectura en `tarifas`.

## Validación

- La consulta de arriba muestra una fecha de los últimos 3 días.

## Escalamiento

- Al cuarto día, a Tesorería: conviene avisar antes de que se frenen las operaciones.
