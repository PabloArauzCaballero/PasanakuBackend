> **AVANCE: 3 / 3 — 100 %.**

# Reporte — El tipo de respuesta no admitido contesta 406

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h24`
- Peldaño: `VERIFIED` con servicios reales y el gateway (grupos, identidad y publicidad). Sin CI todavía.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 406 `AP-VAL-04` en JSON | `:plataforma:comun-web:check` | PASS |
| H1.S1.M2 | Un error sale en JSON con su estado, su código y sus cabeceras | `:plataforma:comun-web:check` | PASS |
| H1.S1.M3 | identidad, kyc e inversiones: el archivo se entrega y el rechazo se lee | `webTest` de los 17 servicios | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
comun-web:check y webTest de los 17 servicios: BUILD SUCCESSFUL, 2386 pruebas, 0 rojas
5 sabotajes, 5 en rojo
por el gateway, con servicios reales: 406 AP-VAL-04 en JSON, y los pedidos normales siguen en 200
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Las suites de integración de los servicios: el cambio está en la capa web.
- publicidad tiene su propio manejador (E3); cuando esto esté en `dev`, E3 quita el suyo.

## Desvíos del plan
- `ErroresSiempreEnJson` no estaba en el pedido: sin él, el 406 no alcanzaba a los errores de negocio.

## Riesgos residuales
- El contrato de las rutas no declara el 406.

## Decisiones y ambigüedades
- Se usa el mismo código que el cuerpo en un formato no admitido (415), `AP-VAL-04`, acordado con E3.
