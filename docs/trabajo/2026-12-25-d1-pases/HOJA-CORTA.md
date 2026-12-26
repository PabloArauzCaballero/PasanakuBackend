# Pase a TEST: qué hacer hoy y mañana

**Hoy sábado se prepara (2 horas, TEST sigue andando). Mañana domingo 27, de 08:00 a 14:00 de Bolivia, se hace el pase (TEST cerrado).** Si hoy no se puede, se prepara el domingo a las 05:30.

- Se trabaja en el servidor, en la carpeta `/opt/aportaya`. Cada paso es un solo comando, y termina en **`SEGUIR`** o en **`PARAR`**.
- Con `PARAR`: no hacer nada más, y mandarle a la orquestadora lo que muestra.
- Si algo se corta o el servidor se reinicia, repetir el mismo comando.
- No pegar claves en ningún chat. Desde ahora nadie fusiona en `test`, y en Coolify nadie aprieta «Redeploy» si esta hoja no lo dice.

## Hoy, sábado

**No empezar hasta que la orquestadora diga que los guiones están revisados.**

**1.** Entrar al servidor y bajar los guiones revisados. Tiene que terminar en `SEGUIR` y mostrar el mismo commit:

```bash
V=65feba8f1c70aa961294aaea3143c82fae74f50d; cd /opt/aportaya && git -C repo fetch -q origin $V && git -C repo show $V:docs/trabajo/2026-12-25-d1-pases/guiones/instalar.sh | bash -s -- $V
```

| # | Qué hacer | ¿Se repite si cambia el código? |
|---|---|---|
| 2 | `bash pase/pase.sh cuentas` — pausa el despliegue automático y prepara las cuentas de los servicios. | No |
| 3 | En Coolify, cargar la lista [«Qué cargar»](./VARIABLES.md#qué-cargar-para-este-pase). Guardar, **sin redesplegar**. | No. Si falta algo nuevo, lo dice el paso 5 |
| 4 | `bash pase/pase.sh correo` — manda un correo de prueba. Confirmar que llegó. | No |
| 5 | `bash pase/pase.sh preparar` — revisa todo, ensaya el cambio sobre una copia y crea los canales. Mandar el resumen a la orquestadora. | **Sí, el domingo** |
| 6 | Avisar a quienes prueban y confirmar a las personas de abajo. | No |

Hoy el paso 5 puede dar `PARAR` en «Corrida completa del CI»: esa se hace con el código final. Todo lo demás se resuelve hoy.

## Mañana, domingo

| Hora | Qué hacer |
|---|---|
| 07:00 | Repetir el paso 1, con el commit que mande la orquestadora, y el paso 5. **Sin `SEGUIR`, no hay pase.** |
| 08:00 | `bash pase/pase.sh cerrar` — cierra TEST, guarda un respaldo y prueba que sirva. |
| 08:30 | Avisar a la orquestadora. **Fusiona ella, nadie más.** |
| 08:35 | `bash pase/pase.sh desplegar` — espera la fusión y la app nueva, construye e instala: unas 2 horas y media. Al terminar, TEST queda abierto. |
| 11:10 | `bash pase/pase.sh comprobar`. Con `SEGUIR`: en Coolify, borrar `APORTAYA_RETENCION_VENCIMIENTO_CRON` y redesplegar. Las personas prueban con la app nueva. |
| 12:00 | `bash pase/pase.sh confirmar`. Sistemas tiene que ver la alarma de prueba. |
| 12:40 | `bash pase/pase.sh abrir` — vuelve a prender lo automático. Mandar el [aviso](./AVISO-A-QUIENES-PRUEBAN.md). |

- **No cerrar TEST después de las 12:00.**
- **Si a las 14:00 no terminó,** llamar a quien decide volver atrás. Volver atrás tiene que terminar antes de las 20:00 y borra lo cargado desde las 08:00.

## Personas que hacen falta

| Quién | Cuántas | Cuándo |
|---|---|---|
| Quien opera el servidor, con acceso a Coolify | 1 | Hoy 2 horas; mañana, de 07:00 a 14:00 |
| Orquestadora, que fusiona | 1 | Mañana, de 07:00 a 14:00 |
| Quien decide volver atrás | 1 | Mañana, por teléfono |
| Personas de prueba, con teléfono Android | 2 distintas | Mañana, de 11:10 a 12:40 |
| Administradores, con su autenticador | 2 distintos | Mañana, de 11:10 a 12:40 |
| Cumplimiento | 2 distintas | Mañana, de 11:10 a 12:40 |
| Publicidad: una carga un negocio y otra lo aprueba | 2 distintas | Mañana, de 11:10 a 12:40 |
| Quien propone y quien aprueba parámetros financieros | 2 distintas | Mañana, de 11:10 a 12:40 |
| Sistemas, para ver la alarma de prueba | 1 | Mañana, de 12:00 a 12:40 |
| Contabilidad y Tesorería | 1 y 1 | Avisadas hoy; mañana, desde las 11:10 |

Una persona puede cubrir dos filas, salvo donde dice «distintas». El detalle está en [PASOS-DE-LA-PERSONA.md](./PASOS-DE-LA-PERSONA.md). Las horas son estimadas: nadie lo ensayó en este servidor.
