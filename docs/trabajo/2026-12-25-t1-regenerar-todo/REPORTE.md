> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Un solo comando para regenerar todo lo generado (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225`
- Peldaño de evidencia alcanzado: `VERIFIED` en Linux.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Sobre dev f280b4499, todo al día | `bash scripts/regenerar.sh` | sale 0, en 1 min 1 s |
| H1.S1.M2 | Con `tarifas.yaml` cambiado, nombra los cinco archivos viejos | lo mismo | sale 1 |
| H1.S1.M3 | `antes_de_subir.sh`: generados, formato, las reglas de comun-pruebas y doce controles de `scripts/` que corre CI, sin base ni Docker | `bash scripts/antes_de_subir.sh` | limpio sale 0 en 1 min 38 s (modo rápido); con un OpenAPI cambiado, un permiso quitado y un archivo de 527 líneas nombra las tres y sale 1 |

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
- Las reglas propias de cada servicio (por ejemplo, el tamaño de sus archivos) corren en su `check`, que necesita la base:
  el comando no las corre, imprime cuáles faltan según lo que se tocó.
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
