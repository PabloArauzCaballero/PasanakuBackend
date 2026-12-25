# ALR-44 · Las alarmas dejaron de revisarse

No está en `reglas.yml`: la da `notificaciones` (`VigilarAlarmas`), porque el evaluador no puede avisar que él mismo se cayó.
Severidad CRITICA. Avisa a los roles `SYSTEMS_ADMIN` y `ADMIN_PLATAFORMA` en la campana del backoffice.

## Síntomas

- El servicio `alarmas` lleva más de 10 minutos sin terminar bien una vuelta. Mientras tanto puede faltar plata o caerse algo sin que avise nadie.
- Se repite cada 4 horas, hasta 6 veces. Cuando vuelve, llega otro aviso.

## Diagnóstico

1. En el servidor: `docker ps -a` y el log de `alarmas`.
2. `ALARMAS APAGADAS: faltan …`: falta una variable. Están en `despliegue/TEST.md`, «Tableros y alarmas».
3. `PROBLEMA ALR-xx: no se pudo evaluar`: una regla falla y la vuelta no se cuenta como completa. El texto dice cuál y por qué.
4. `identidad no abrio sesion`: venció o cambió la cuenta de servicio; vence a los 90 días.
5. `aviso a correo a los superusuarios sin entregar`: las alarmas andan y llegan a la campana, pero no salen por correo. El texto dice por qué.

## Acciones seguras

- Reiniciar el contenedor `alarmas`. No guarda datos del negocio.
- Mientras no vuelva, mirar a mano Sistemas → Servicios y la conciliación de custodia.

## Recuperación

- Cargar lo que falta o renovar la cuenta con `despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh alarmas`.

## Validación

- Llega «Las alarmas volvieron a revisarse». Después, pedir la prueba (`ALR-43`).

## Escalamiento

- Si en una hora no volvió, a `ADMIN_PLATAFORMA`.
