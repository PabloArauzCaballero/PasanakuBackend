> **AVANCE: 2 / 2 — 100 %.**

# Reporte — Un solo comando para regenerar todo lo generado (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225`
- Peldaño de evidencia alcanzado: `VERIFIED` en Linux.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Sobre dev f280b4499, todo al día | `bash scripts/regenerar.sh` | sale 0, en 1 min 1 s |
| H1.S1.M2 | Con `tarifas.yaml` cambiado, nombra los cinco archivos viejos | lo mismo | sale 1 |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
Estaban viejos y se regeneraron. Revisalos y sumalos a tu commit (los de clientes/, con 'git add -u -- clientes/'):
  apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json
  servicios/auditoria/src/main/resources/catalogo/catalogo-operaciones.json
  postman/humo/tarifas.humo.postman_collection.json
  clientes/dart/tarifas/lib/aportaya_cliente_tarifas.dart
  postman/coleccion/tarifas.postman_collection.json
```
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- No se probó en macOS ni en Windows.
- El ensayo no llegó a dejar viejo un ejemplo de `packages/simulado/ejemplos`; el generador corre igual.
- `docs/auditoria-produccion/endpoints.md` está atrasado en dev (dice 493 rutas; son 548). CI no lo compara, así que no se
  incluyó: cambiaría en casi todos los PR.

## Desvíos del plan
ninguno

## Riesgos residuales
- Un generador que se agregue a CI hay que sumarlo también acá.

## Decisiones y ambigüedades
- No hace commit ni agrega nada al índice: quien lo corre revisa.
