# ALR-06 · Administrador sin correo confirmado

Regla: `despliegue/alertas/reglas.yml` (`ALR-06`, severidad ALTA). Responsable: rol `RESPONSABLE_SEGURIDAD`.
Escala a: `ADMIN_PLATAFORMA`. Evento de aviso: `OPERACION_ADMINISTRADOR_SIN_CORREO`.

## Síntomas

- Personal activo con rol `SUPER_ADMIN`, `ADMIN_PLATAFORMA`, `SYSTEMS_ADMIN` o `RESPONSABLE_SEGURIDAD` no tiene un correo registrado
  para avisos. Si alguien cambia su acceso, no se entera.
- El mismo número está en el tablero de sistemas: «Administradores sin correo confirmado». Tiene que ser cero.

## Diagnóstico

La evidencia lista hasta cinco, con el comienzo de su identificador y su rol; nunca el correo.

- **Son todos:** falta `CONTACTO_LLAVES` en `identidad`. Lo dice en el registro al arrancar.
- **Son algunos:** tienen una cuenta anterior a las invitaciones y todavía no entraron desde que el backoffice pide confirmar el
  correo, o no tienen correo cargado.

## Acciones seguras

- Pedirle a la persona que entre al backoffice: antes de seguir le pide un código que llega a su correo.
- Si no tiene correo cargado o es el equivocado, corregirlo en *Sistemas → Usuarios internos*.
- No escribir `correo_verificado_en` a mano: diría que alguien comprobó una casilla que nadie comprobó.

## Recuperación

- Al confirmar, el canal se registra solo en unos segundos. Los avisos que ya se descartaron no se reenvían.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-06 RESUELTA cuando no queda ninguno
```

## Escalamiento

- Un `SUPER_ADMIN` que no puede entrar porque su correo no está confirmado: «No puedo entrar» le manda un enlace al correo cargado, y
  usarlo también lo confirma. Lo aprueba otra persona.

## Ver también

[[ingreso-al-backoffice]] · [[ALR-05-correo-cerca-del-tope]]
