# ALR-68 · Hay accesos de un negocio sin verificar

Regla: `despliegue/alertas/reglas.yml` (`ALR-68`, severidad ALTA). Responsable: rol `ADMIN_PLATAFORMA`.
Escala a: `RESPONSABLE_SEGURIDAD`. Evento de aviso: `OPERACION_COLA_DETENIDA`.

## Síntomas

- Una persona que debería atender un negocio no ve su bandeja. También puede ser una baja que no se terminó de aplicar: en los
  dos casos el acceso está **negado**.

## Diagnóstico

Cuántos son (sólo el conteo):

```sql
SELECT cuantos FROM aportes.fn_ops_accesos_sin_verificar();
```

1. En la bitácora de `conversaciones`, buscar `acceso sin verificar`: dice el negocio y la versión, y la falla está al lado.
2. El aviso queda en `aportaya.publicidad.miembro_de_socio_actualizado.DLT` (un rol que `conversaciones` no conoce también).

No cuenta el aviso de una persona que no existe: no hay a quién negar. Queda solo en la cola muerta del tema
`aportaya.publicidad.miembro_de_socio_actualizado`, sin alarma propia.

## Acciones seguras

- Corregir primero la causa (permiso, columna, versión del servicio). Reprocesar antes solo repite la falla.
- **No** editar `miembro_socio_chat` a mano.

## Recuperación

- Reprocesar la cola muerta ([[reproceso-cola-muerta]]). Se corrige con ese aviso o con uno posterior de la misma persona;
  uno anterior no la vuelve a abrir.
- El reproceso intenta **3 veces** por mensaje. Agotadas, ya no se reintenta solo: un cambio nuevo de esa persona en el
  negocio (desde `publicidad`) la corrige.

## Validación

- La consulta da cero y la persona ve, o no ve, los chats del negocio según corresponda.

## Escalamiento

- Si pasa una hora sin corregirse: `RESPONSABLE_SEGURIDAD`.
