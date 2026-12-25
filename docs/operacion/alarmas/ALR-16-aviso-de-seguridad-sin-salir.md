# ALR-16 · Un correo de seguridad obligatorio no salió

Regla: `despliegue/alertas/reglas.yml` (`ALR-16`, severidad CRITICA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `RESPONSABLE_SEGURIDAD`. Los dos reciben el aviso en la campana del backoffice, que no depende del correo. Umbral **provisorio**.

## Síntomas

- Alguien cambió el acceso de un operador y el correo obligatorio a los superusuarios falló, se suprimió o sigue sin salir después de 15 minutos.

## Diagnóstico

```sql
SELECT * FROM aportes.fn_ops_avisos_de_seguridad_sin_salir(15);
```

- `FALLIDA`: el proveedor de correo lo rechazó. Ver Sistemas → Proveedores y si suena ALR-06.
- `SUPRIMIDA`: una regla decidió no mandarlo. Para un aviso obligatorio no tendría que pasar: escalar.
- `CREADA`, `PROGRAMADA` o `EN_COLA`: el despacho está detenido. Ver `notificaciones` y si suena ALR-08.

## Acciones seguras

- **Revisar ya el cambio de acceso** en Sistemas → Accesos y confirmar con quien lo hizo que es legítimo. El correo existe para eso.
- Avisarles a los superusuarios por otro medio.

## Recuperación

- Arreglar el proveedor o el despacho. Lo que quedó en cola sale solo; lo `FALLIDA` no se vuelve a mandar.

## Validación

- La consulta no devuelve filas. Un aviso fallido sale de la cuenta a las 24 horas, aunque nadie lo haya resuelto.

## Escalamiento

- Si nadie reconoce el cambio de acceso, es un incidente de seguridad: `RESPONSABLE_SEGURIDAD`, de inmediato.
