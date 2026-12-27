# ALR-21 · La historia de un grupo o un sorteo aparece alterada

Regla: `despliegue/alertas/reglas.yml` (`ALR-21`, severidad CRITICA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `RESPONSABLE_SEGURIDAD`. Los dos reciben el aviso en la campana del backoffice.

## Síntomas

- Hay un incidente «La historia sellada de un grupo aparece alterada» o «Un sorteo publicado no se puede verificar». El registro afectado está en su descripción: es el grupo o el sorteo.

## Diagnóstico

1. Ver desde qué bloque falla. Lo dice el evento:

```sql
SELECT ocurrido_en, payload->>'primerBloqueFallido' AS bloque, payload->>'componenteFallido' AS que_fallo
  FROM transparencia.evento_dominio
 WHERE tipo = 'transparencia.cadena_rota' AND agregado_id = '<registro>' ORDER BY ocurrido_en DESC LIMIT 1;
```

2. `HASH_CONTENIDO`: cambió un hecho sellado. `HASH_BLOQUE`: cambió el bloque. `HASH_ANTERIOR` o `SECUENCIA`: falta o se cambió un bloque del medio.
3. Buscar quién escribió con un rol que no es el del servicio: `svc_transparencia` no puede modificar bloques (R-AUD-01).
4. Comparar con el último respaldo bueno, **restaurado en otra base**.

## Acciones seguras

- Guardar una copia de los bloques del grupo antes de cualquier otra cosa.
- **No** editar ni volver a sellar los bloques: borra la evidencia.
- Si hay señales de un acceso indebido, seguir el procedimiento de incidentes de seguridad.

## Recuperación

En Sistemas › Incidentes se avanza de a una etapa: mitigado, post mortem (con la causa) y resuelto. La alarma calla cuando no queda ninguno sin resolver. Si la base se tuvo que restaurar, el control del día siguiente lo confirma.

## Validación

- La página pública de verificación del grupo dice que la cadena está íntegra.
- El control de las 04:45 no vuelve a abrir el incidente.

## Escalamiento

- Siempre, y en el momento, a Seguridad. Un solo bloque alterado puede ser el rastro de un acceso indebido.
