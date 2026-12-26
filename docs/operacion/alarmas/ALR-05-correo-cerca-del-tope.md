# ALR-05 · Correo cerca del tope diario

Regla: `despliegue/alertas/reglas.yml` (`ALR-05`, severidad ALTA). Responsable: rol `ADMIN_PLATAFORMA`.
Escala a: `RESPONSABLE_SEGURIDAD`. Evento de aviso: `OPERACION_CORREO_CERCA_DEL_TOPE`.

Todos los correos salen por una casilla de Gmail, que admite un número fijo cada 24 horas corridas: 500 en una cuenta
`@gmail.com` y 2.000 en Google Workspace pago (páginas de ayuda de Google, leídas el 2026-12-25). Si se pasa, Google corta la
casilla hasta 24 horas y **tampoco salen los códigos de ingreso**.

## Síntomas

- En las últimas 24 horas los avisos pasaron el `correo_aviso` por ciento de `correo_tope`, o una de las partes de identidad
  o una sola red pasó el `correo_identidad_aviso` por ciento de su tope.
- El registro de `notificaciones` dice `Tope diario de envios: van N de TOPE en 24 horas`. La métrica es
  `aportaya.notificaciones.correo.enviados_24h`.
- Con el tope lleno, envíos con `codigo_error = 'TOPE_DIARIO_DEL_CORREO'`: están esperando, no se perdieron.

La casilla la comparten dos servicios y cada uno cuenta lo suyo: 180 `notificaciones` y 310 `identidad` (confirmar dinero 200,
alta 35, personal y sus invitaciones 30, ingreso 20, recuperar la clave 15, invitaciones de negocios 10). La suma queda por debajo de 500. El registro de `identidad` dice
`Cupo de envios de PARTE: van N de TOPE`.

## Diagnóstico

La evidencia lista los cinco avisos que más correos usaron.

- **Un solo tipo domina y no es normal:** puede ser un aviso repetido por un defecto. Buscar su servicio de origen.
- **Muchos de seguridad:** puede ser un ataque a las cuentas. Tratarlo como incidente.
- **`identidad ALTA` arriba:** puede haber más personas registrándose, o alguien pidiendo códigos de más. Los ingresos y las
  invitaciones siguen saliendo.
- **`identidad ALTA desde una misma red`:** muchas altas desde una misma conexión. En Bolivia el celular, una feria o una oficina
  comparten la misma dirección: antes de pensar en un abuso, mirar si es eso. Si lo es, subir `IDENTIDAD_CORREO_ALTA_POR_RED`.
  Se guarda una huella de la red; no se puede volver a la IP.
- **`identidad INGRESO` o `RECUPERACION desde una misma red`:** cada red puede pedir 8 códigos de ingreso y 6 de recuperación por
  día. Con el celular muchas personas salen por la misma dirección: alguien que nunca pidió un código puede no recibirlo por
  los que pidieron otros. Quien ya entró desde su teléfono no lo necesita. Si las cuentas son distintas y cada una pidió uno o
  dos, es uso normal: subir `IDENTIDAD_CORREO_INGRESO_POR_RED` o `IDENTIDAD_CORREO_RECUPERACION_POR_RED`, sin pasar del total de
  su parte (20 y 15). Si son muchos pedidos sobre pocas cuentas, tratarlo como incidente y no subirlo.
- **`identidad DINERO` arriba:** al llenarse, quien no tiene autenticador no puede confirmar pagos ni retiros por un rato; se le
  avisa y su operación queda sin hacer. Pedir a las personas que activen el autenticador, que no gasta correo. Si unas pocas
  cuentas gastan casi todo, tratarlo como incidente.
- **`identidad RECUPERACION` o `INGRESO` arriba:** pueden ser cuentas tomadas. Tratarlo como incidente.
- **Reparto normal:** hay más personas. El tope quedó chico.

## Acciones seguras

- Nada se pierde: lo que no entra vuelve a intentarse cada hora y queda siempre en la app. La seguridad sale primero.
- Subir `NOTIFICACIONES_CORREO_TOPE_DIARIO` o una `IDENTIDAD_CORREO_*` **solo** si la casilla de verdad admite la suma, y
  cambiar en `reglas.yml` el parámetro que le corresponde al mismo valor.
- No borrar filas de `cola_envio` para «vaciar»: son avisos con plazo que alguien espera.

## Recuperación

- La ventana se corre sola: a medida que los correos cumplen 24 horas, salen los que esperan.
- Si el volumen es permanente, hace falta un proveedor de envío masivo.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-05 RESUELTA cuando baja del porcentaje
```

**Al cambiar un tope** (`IDENTIDAD_CORREO_*` o `NOTIFICACIONES_CORREO_TOPE_DIARIO`), cambiar también el mismo valor en
`parametros` de `despliegue/alertas/reglas.yml`: la alarma no lee las variables del entorno.

## Escalamiento

- Google ya cortó (`codigo_error = 'CUOTA_AGOTADA'` en envíos de seguridad): avisar a `RESPONSABLE_SEGURIDAD`; hay personas
  que no pueden entrar.

## Ver también

[[ALR-03-cola-detenida]]
