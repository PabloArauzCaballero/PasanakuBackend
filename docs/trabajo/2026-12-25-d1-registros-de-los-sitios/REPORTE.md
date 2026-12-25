# Reporte — Los registros de los sitios guardan la ruta, no la consulta

> **AVANCE: 3 / 3 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/d1-pases-20261225-h25`
- Peldaño de evidencia: `TESTED`. No se desplegó, y faltan el CI y la revisión de R4.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La prueba detecta el problema | `scripts/probar_registro_nginx.sh`, con las configuraciones de `dev` | en rojo, como se esperaba |
| H1.S1.M2 | Los tres sitios escriben la ruta sin la consulta | `scripts/probar_registro_nginx.sh` | 24 de 24 |
| H1.S1.M3 | Caché, WebSocket y reenvío de la app web, sin cambios | `apps/movil/docker/probar-nginx.sh` | 17 de 17 |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/registros.txt](./evidencia/registros.txt). Capturas: ninguna, sin cambio visual.

## No cubierto
- La prueba usa un gateway doble en el mismo contenedor, no Kong.
- Un dato que viaje en la ruta misma, y no en la consulta, se sigue escribiendo.
- Lo que nginx escriba con nivel `crit` o más grave conserva su formato fijo, con la dirección entera. Son fallas del propio servidor, no de un pedido común.
- Traefik: su configuración no está en el repositorio.

## Desvíos del plan
ninguno

## Riesgos residuales
Los errores de nivel `error` (gateway caído, tiempo agotado, cuerpo demasiado grande) ya no traen su texto. Se ven por el estado (`502`, `504`, `413`), la dirección del gateway y su respuesta. La prueba no corre en el CI: hay que sumarla.

## Decisiones y ambigüedades
Se sigue el formato que ya usa Kong en `docker-compose.coolify.yml`. No se registra el navegador ni la página de origen, que el formato de fábrica sí guardaba.
