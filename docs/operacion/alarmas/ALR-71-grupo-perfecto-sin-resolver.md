# ALR-71 · Hay grupos que esperan de más para saber si fueron «Grupo perfecto»

Regla: `despliegue/alertas/reglas.yml` (`ALR-71`, severidad NORMAL). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER`. Va reservada porque la resuelve quien decide los descargos. Umbral **provisorio**: 30 días (`logro_dias`).

Cuando un grupo termina su ciclo con un expediente de atraso abierto, el logro espera a que el expediente se cierre. Una revisión lo
mira cada hora. Mientras espera, el grupo no recibe el logro ni la devolución anticipada del fondo.

## Síntomas

- Un grupo que terminó pregunta por qué no se le reconoce el logro.

## Diagnóstico

Cuántos, desde cuándo y cuántos hace más de tres horas que nadie mira (sólo conteos):

```sql
SELECT cuantos, desde, sin_revisar FROM aportes.fn_ops_logros_pendientes(30);
```

1. **`sin_revisar` mayor que cero**: es técnico. Avisar a `SYSTEMS_ADMIN`: `transparencia` está caído, o su revisión no corre
   (`aportaya.logros.grupo-perfecto.revision-habilitada`). Con más de 200 esperando, una vuelta no los mira a todos y puede dar mayor
   que cero sin que haya una falla.
2. **`sin_revisar` en cero**: la revisión los mira y no puede decidir. Buscar «grupos perfectos pendientes» en la bitácora de
   `transparencia`:
   - **«siguen»**: hay un expediente abierto. Mirar **Descargos por resolver**, **Apelaciones por resolver** y **Expedientes sin aviso**.
   - **«con error»**: `aportes` o `garantia` no contestan, o un dato no cierra. Avisar a `SYSTEMS_ADMIN`.

Para saber qué grupos son, desde la conexión de administración:

```sql
SELECT grupo_id, ciclo, pendiente_desde, revisado_en FROM transparencia.logro_pendiente
 WHERE estado = 'PENDIENTE' ORDER BY pendiente_desde;
```

## Acciones seguras

- Resolver el descargo o la apelación que falta, por la pantalla y por su mérito: el logro no es motivo para apurar una decisión.
- Si el expediente está sin aviso, pedir el aviso desde **Expedientes sin aviso**: el plazo corre entero desde ahí.
- **No** cambiar `logro_pendiente` ni cargar el logro a mano: al otorgarse también se devuelve el fondo.

## Recuperación

- Sola, en la vuelta siguiente a que se cierre el expediente. Si el atraso quedó firme, se descarta sin otorgar.

## Validación

- La función da cero en `cuantos`.

## Escalamiento

- Si el expediente lleva más de 60 días abierto: `COMPLIANCE_MANAGER`.
