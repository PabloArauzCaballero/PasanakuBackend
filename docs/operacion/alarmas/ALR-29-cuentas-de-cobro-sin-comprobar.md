# ALR-29 · No se puede comprobar de quién es una cuenta de cobro

Regla: `despliegue/alertas/reglas.yml` (`ALR-29`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Hay personas que intentan registrar la cuenta donde cobran y no pueden: `entregas` no logra preguntarle a `kyc` si la cuenta es suya.

## Diagnóstico

En Grafana, `entregas_titularidad_sin_comprobar_total` por `causa`:

1. `http_401`, `http_403` o `sin_credencial`: la credencial de servicio de `entregas` falta o no sirve. No se arregla sola.
2. Otra causa: `kyc` está caído o lento. Seguir ALR-38.

## Acciones seguras

- Corregir la credencial en el entorno y reiniciar `entregas`.
- **No** registrar cuentas a mano sin comprobar de quién son.

## Recuperación

- Las personas vuelven a intentar: no quedó nada a medias.

## Validación

- El contador deja de subir y una cuenta de prueba se registra.

## Escalamiento

- A los 30 minutos, al dueño de `kyc`.
