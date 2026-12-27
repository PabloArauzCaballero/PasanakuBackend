# ALR-60 · Hay cambios de acceso de un negocio que no llegaron a los chats

Regla: `despliegue/alertas/reglas.yml` (`ALR-60`, severidad ALTA). Responsable: rol `ADMIN_PLATAFORMA`.
Escala a: `RESPONSABLE_SEGURIDAD`. Umbral **provisorio**: cinco minutos seguidos con cambios sin avisar.

## Síntomas

- Alguien que se sumó a un negocio no ve su bandeja, o alguien a quien se le quitó el acceso la sigue viendo.
- Esta alarma **solo** cuenta lo que `publicidad` todavía no envió. Lo que llegó a los chats y no se pudo aplicar es de
  ALR-61 y ALR-62.

## Diagnóstico

Cuántos faltan (sólo el conteo):

```sql
SELECT cuantos FROM aportes.fn_ops_accesos_de_negocio_sin_avisar();
```

1. **¿`publicidad` está sano?** El aviso lo manda su trabajo `publicidad.difusion-de-miembros`, cada pocos segundos.
2. **¿El trabajo quedó tomado?** Mirar su fila en `publicidad.shedlock`: se libera sola a los dos minutos.
3. **¿Suena también ALR-03?** Entonces el aviso está escrito y no sale: seguir ese procedimiento.
4. **Si el conteo da cero y alguien igual ve de más**, el aviso salió y `conversaciones` no lo aplicó. Con la base caída lo
   reintenta solo hasta lograrlo. Si lo rechazó, está en `aportaya.publicidad.miembro_de_socio_actualizado.DLT`.
5. Para lo que `conversaciones` recibió y no aplicó: ALR-61 (quedó negado) y ALR-62 (no se pudo ni marcar).

## Acciones seguras

- Levantar o reiniciar `publicidad` o `conversaciones`: al volver siguen desde donde quedaron.
- **No** editar `miembro_socio_chat` ni `version_difundida` a mano: un aviso posterior puede quedar ignorado.

## Recuperación

- Sola, cuando vuelve el servicio. Avisar dos veces el mismo cambio no hace nada.
- Si quedó en la cola muerta, seguir ALR-61: el reproceso tiene un tope de 3 intentos por mensaje.

## Validación

- La consulta da cero y la persona ve, o deja de ver, los chats del negocio.

## Escalamiento

- Si es una baja y pasan 15 minutos sin aplicarse: `RESPONSABLE_SEGURIDAD`.
