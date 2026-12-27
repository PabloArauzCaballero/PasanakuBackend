# Guiones que escriben roles directo en la base

Para D1 y quien opere un pase. Salen de buscar en el código quién escribe `asignacion_rol` o `rol_permiso` fuera de `identidad`.

**Qué los alcanza.** Los pares incompatibles (R-SEG-21) sí: los rechaza la base, venga de donde venga la escritura. La segunda persona
para un rol de riesgo alto **no**: la exige el servicio, y estos guiones no pasan por él.

**Quién puede correrlos.** Quien tenga acceso de administración al servidor y la clave del dueño de la base. Ese acceso es el control:
conviene que sean las mismas personas que administran accesos, y que cada corrida en TEST se anote en el registro de operaciones.

## En TEST, a mano

Los cuatro se niegan a correr si identidad no tiene el perfil `local`, que producción no usa.

| Guion | Qué escribe | Riesgo alto |
|---|---|---|
| `despliegue/ensayos/sembrar_operador_test.sh` | Desde el 2026-12-26, a nadie: solo retira la cuenta `OPER-TEST-01` | No |
| `despliegue/ensayos/sembrar_test.sh` | Cuentas sintéticas; una es operador con `ADMIN_PLATAFORMA` | Sí |
| `despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh` | Una cuenta por servicio, con su rol `SERVICIO_*` | Depende del rol |
| `despliegue/ensayos/sembrar_socio_test.sh` | Un socio sintético con `ANUNCIANTE` | No |

## En cada despliegue, automático

| Guion | Qué escribe | Freno |
|---|---|---|
| `despliegue/aplicar-esquema.sh`, con `sql/60_semillas/10-roles-y-permisos.sql` | Los permisos de cada rol. No asigna roles a personas | Revisión del PR que cambia la siembra |

## Solo en desarrollo o en un ensayo local

| Guion | Freno |
|---|---|
| `sql/61_dev/*.sql` | La base tiene que estar marcada `app.entorno = 'dev'` |
| `scripts/ciclo_central_recorrido.py` | La misma marca |
| `despliegue/ensayos/arranque/sembrar_usuarios.sh` | Escribe en el contenedor de su propio ensayo |
| `despliegue/ensayos/integracion/lib.py` | Escribe en el contenedor de su propio ensayo |
| `despliegue/ensayos/alarmas/ensayo_alarmas.sh` | Escribe en una base descartable |

## Para producción

- Ninguno de estos guiones asigna roles a personas en producción. Las primeras cuentas entran por la siembra de identidad de #993.
- Un control que también alcance a estos guiones tiene que vivir en la base. Está anotado para la parte B.
