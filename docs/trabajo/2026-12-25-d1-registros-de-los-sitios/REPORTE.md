# Reporte — Los registros de los sitios guardan la ruta, no la consulta

> **AVANCE: 6 / 6 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/d1-pases-20261225-h25`
- Peldaño de evidencia: `TESTED`. No se desplegó, y falta el CI. R4 aprobó 046165af9; lo agregado después (M4 a M6) espera su revisión.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La prueba detecta el problema | `scripts/probar_registro_nginx.sh`, con las configuraciones de `dev` | en rojo, como se esperaba |
| H1.S1.M2 | Los tres sitios escriben la ruta sin la consulta | `scripts/probar_registro_nginx.sh` | 24 de 24; con lo de M4, 42 de 42 |
| H1.S1.M3 | Caché, WebSocket y reenvío de la app web, sin cambios | `apps/movil/docker/probar-nginx.sh` | en verde |
| H1.S1.M4 | Se corta también en `#`, `%3F` y `%23`; el identificador se copia solo si es un UUID o 32 hexadecimales | `scripts/probar_registro_nginx.sh` | 42 de 42 |
| H1.S1.M5 | Kong no escribe la consulta con un servicio caído | `despliegue/kong/probar_registro.sh <imagen>` | en rojo con la imagen anterior; 5 de 5 con la nueva, tres veces |
| H1.S1.M6 | La guardia de Kong, sin cambios | `despliegue/kong/probar_guardia.sh <imagen>` | `GUARDIA OK` |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/registros.txt](./evidencia/registros.txt) y [evidencia/registros-ajustes-de-r4-y-kong.txt](./evidencia/registros-ajustes-de-r4-y-kong.txt). Capturas: ninguna, sin cambio visual.

## No cubierto
- Los sitios se prueban con un gateway doble y Kong por separado, no uno detrás del otro.
- Un dato que viaje en la ruta misma, y no en la consulta, se sigue escribiendo.
- Lo que nginx escriba con nivel `crit` o más grave conserva su formato fijo, con la dirección entera. Son fallas del propio servidor, no de un pedido común.
- Traefik: su configuración no está en el repositorio.

## Desvíos del plan
ninguno

## Riesgos residuales
Los errores de nivel `error` (gateway caído, tiempo agotado, cuerpo demasiado grande) ya no traen su texto. Se ven por el estado (`502`, `504`, `413`), la dirección del gateway y su respuesta. Las dos pruebas no corren en el CI: se suman con #1050.

En Kong, desde `crit` se dejan de ver sus avisos propios (un servicio marcado como caído, las trazas que no pudo enviar). Queda el registro de accesos, donde un `502` lleva la dirección y el rid, pero no la ruta: Kong ya la cambiaba por la de su página de error. Para un diagnóstico se puede subir el nivel con `KONG_LOG_LEVEL`, y volver a bajarlo.

## Decisiones y ambigüedades
El nivel de Kong va en su `Dockerfile`, como los procesos de trabajo: vale para TEST, producción y la máquina de desarrollo. Se sigue el formato que ya usa Kong en `docker-compose.coolify.yml`. No se registra el navegador ni la página de origen, que el formato de fábrica sí guardaba.
