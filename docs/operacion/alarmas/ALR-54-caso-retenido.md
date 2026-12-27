# ALR-54 · Un aviso que no sale retiene a su caso

Regla: `despliegue/alertas/reglas.yml` (`ALR-54`, severidad CRITICA: sale también por correo). Responsable: rol `ADMIN_PLATAFORMA`.
Escala a: `RESPONSABLE_SEGURIDAD`. Evento de aviso: `OPERACION_COLA_DETENIDA`.

Los avisos de un mismo caso (el mismo `agregado_id`) salen siempre en orden. Si uno falla, los posteriores de ese caso esperan;
los de otros casos siguen. Esta alarma dice que hay casos esperando hace más de `cola_minutos`.

## Síntomas

- La evidencia trae el esquema, cuántos casos están retenidos y desde cuándo.
- Para esas personas u operaciones, lo que pasó después del aviso trabado no llega a los demás servicios.

## Diagnóstico

Qué aviso retiene y por qué (solo lectura; no copiar `payload`, puede tener datos de personas):

```sql
SELECT r.id, r.tipo, r.estado, r.intentos, r.ocurrido_en, left(r.ultimo_error, 200) AS error
  FROM <esquema>.evento_dominio r
 WHERE r.estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO') AND r.ultimo_error IS NOT NULL
   AND EXISTS (SELECT 1 FROM <esquema>.evento_dominio p
                WHERE p.agregado_id = r.agregado_id AND p.estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')
                  AND (p.ocurrido_en, p.id) > (r.ocurrido_en, r.id))
 ORDER BY r.ocurrido_en LIMIT 20;
```

- **Muchos casos y el mismo error de conexión:** es Kafka, no los avisos. Seguir [[ALR-03-cola-detenida]]; no apartar nada.
- **Un caso, con un error propio del aviso** (demasiado grande, tópico que no existe): corregir la causa. El relevo lo vuelve a
  intentar solo cada 5 minutos y el caso se destraba en orden.

## Acciones seguras

1. **Primero, corregir la causa.** Apartar es para el aviso que no se va a poder publicar nunca.
2. **Nunca** cambiar `estado` a mano en la base: no queda quién lo hizo, ni por qué, ni cómo deshacerlo.
3. Apartar pide **un motivo y dos personas distintas**. Al confirmarse, los posteriores de ese caso salen **sin** el apartado: hay
   que entender antes qué hace cada servicio que los recibe si el anterior falta. En rutas de dinero (`nucleo_financiero`,
   `aportes`, `entregas`, `garantia`), con el visto bueno de Tesorería.

### Apartar

Es un proceso de una vez, con la imagen y la configuración del servicio dueño del aviso. `<acción>` es una de las de la tabla:

```bash
docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml run --rm --no-deps \
  -e APORTAYA_OUTBOX_APARTADO_ACCION=<acción> \
  -e APORTAYA_OUTBOX_APARTADO_EVENTO=<id del aviso> \
  -e APORTAYA_OUTBOX_APARTADO_PERSONA=<usuario de quien lo corre> \
  -e APORTAYA_OUTBOX_APARTADO_MOTIVO="<por qué>" \
  -e SPRING_KAFKA_LISTENER_AUTO_STARTUP=false \
  -e APORTAYA_OUTBOX_HABILITADO=false \
  <servicio>
```

| Paso | Acción | Quién | Qué hace |
| --- | --- | --- | --- |
| 1 | `VER` | cualquiera de las dos | No cambia nada. Lista los avisos posteriores del caso que quedarían sueltos. |
| 2 | `PROPONER` | primera persona, con motivo | Lo deja propuesto. Todavía no se suelta nada. |
| 3 | `VER` | segunda persona | Mira la lista de nuevo: puede haber crecido. |
| 4 | `CONFIRMAR` | segunda persona | El aviso queda `APARTADO` y su caso sigue. |

Código de salida `0`: hecho. `3`: no se podía, y el log dice por qué. El motivo no lleva nombres ni datos de personas.

**Límite:** el proceso compara los dos usuarios que se le declaran; no inicia sesión por cada uno. Cada persona lo corre con su
propio acceso al servidor.

### Deshacer

`VOLVER`, con motivo: el aviso vuelve a la espera con su fecha de siempre y sale antes que los de su caso que sigan sin salir. Si
alguno posterior ya salió, el log lo dice: el aviso va a llegar después de ese. Sobre una propuesta sin confirmar, la retira.

### Antes de volver al código anterior

Un código que no conoce los avisos apartados (anterior a `7aa0e5b16`) no admite el estado `APARTADO`: su esquema **frena sin cambiar
nada**. Con `volver-a.sh`, que no toca el esquema, no frena, pero ese código no los ve y no salen nunca. Por eso, primero y con la imagen
nueva todavía en pie, que es la única que tiene `VOLVER`:

1. Listar los apartados de todos los servicios con la consulta de `despliegue/TEST.md`, «Antes de volver a un código que no conoce los
   avisos apartados».
2. Correr `VOLVER` en cada uno. No cambiar el estado a mano: se pierde quién lo devolvió.
3. Repetir la consulta hasta que no liste nada, y recién ahí volver atrás.

## Recuperación

- Corregida la causa, el caso sale solo y en orden.
- Lo apartado **no se pierde ni vuelve solo**. Revisar en cada guardia que no quede ninguno olvidado:

```sql
SELECT a.evento_id, a.motivo, a.confirmado_en FROM <esquema>.evento_apartado a
 WHERE a.confirmado_en IS NOT NULL AND a.vuelto_en IS NULL ORDER BY a.confirmado_en;
```

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-54 RESUELTA cuando ningún caso espera
```

## Escalamiento

- Un caso de dinero retenido más de una hora, o un aviso que hay que apartar en esos servicios: `RESPONSABLE_SEGURIDAD` y Tesorería.

## Ver también

[[ALR-03-cola-detenida]] · [[outbox-backlog]]
