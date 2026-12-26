> **AVANCE: 2 / 2 — 100 %.**

# Reporte — El despliegue repite el cambio de base si choca con un servicio en marcha

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h27`
- Peldaño de evidencia alcanzado: `TESTED`, con PostgreSQL 16, el esquema de verdad y choques reales. No corrió en el servidor.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Ante `deadlock detected` del esquema espera y repite, hasta tres veces; otro error frena a la primera | `probar_choque_del_esquema.sh` | PASS |
| H1.S1.M2 | La prueba del guion completo vuelve a pasar | `probar_reconstruir.sh` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
probar_choque_del_esquema.sh
  un choque:            1 «deadlock detected», «la base quedo como estaba», 2 intentos, entra
  choca siempre:        3 choques, 3 intentos, frena
  otro error:           1 intento, frena
  fuera del esquema:    1 intento, frena
fallos: 0

sabotaje, sin el reintento                    fallos: 6
sabotaje, para cualquier construcción         fallos: 1

probar_reconstruir.sh   salida 0 · PASS 48 · FAIL 0
```
- De dónde sale: en el ensayo del pase chocó 1 de 11 corridas, con los 17 servicios consultando.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- El servidor real, Coolify y una base del tamaño de la de TEST.

## Desvíos del plan
- `probar_reconstruir.sh` ya fallaba en la base, igual con el cambio que sin él (7 PASS, 11 FAIL): su repositorio de juguete no tenía el portal de socios, que el guion construye. Se lo agregué.

## Riesgos residuales
- Con el choque repetido tres veces el despliegue frena y queda para el reintento que ya existía. La guía además detiene los servicios antes.
- El guion no se instala solo en el servidor: lo instala el paso 4-C de la guía.

## Decisiones y ambigüedades
- Espera 60 y 120 segundos entre intentos: es la espera que el guion ya usa para las fallas pasajeras.
