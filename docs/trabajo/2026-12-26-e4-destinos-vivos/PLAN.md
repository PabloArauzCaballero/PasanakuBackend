# Plan — Una prueba que recorre todos los destinos de la app

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend (app Flutter) · Predecesor: `2026-12-26-e4-sin-conexion-y-grupo-en-curso`
- Resultado observable: si un botón, un aviso o un enlace lleva a una ruta que no existe o a «todavía no está disponible», CI lo dice.
- Kill-test: cambiar un destino por una ruta inventada; la prueba tiene que fallar.

## Alcance
- IN: `test/unidad/destinos_vivos_test.dart` y el destino roto del final de la baja (`/`).
- OUT: `lib/navegacion/rutas.dart`: `/pasanaku` lo arregla la condición 224 (E8).
- Ambigüedades: ninguna.

## H1 — Ningún destino muerto
**CA:** Dado un destino usado en el código, cuando se resuelve, entonces abre una pantalla real. **DoD:** la prueba en verde con la 224. **Estado:** HECHO

### H1.S1 — La prueba
**CA:** ídem hito. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Leer los destinos del código y resolverlos con el enrutador real | Encuentra más de 40 y marca uno inventado | `flutter test test/unidad/destinos_vivos_test.dart` → 2 de 3 en verde hoy | HECHO |
| H1.S1.M2 | El final de la baja vuelve al perfil, no a `/`, que no existe | El destino abre una pantalla | la misma prueba ya no lo lista | HECHO |
| H1.S1.M3 | En verde con la 224 | 3 de 3 | la misma prueba, sobre la rama de E8 | HECHO |

H1.S1.M3 se cerró el 2026-12-27: el cambio de E8 ya está en `dev`. Lo de abajo es cómo se probó mientras faltaba.
Simulado contra su contrato (`/pasanaku` redirige a `/pasanaku/mi-estado`) en tres niveles: aceptado, 3 de 3 en verde; límite,
los enlaces de afuera con y sin parámetro; inválido, una ruta inventada se marca.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Fusionar esto antes que la 224 | CI en rojo | No se fusiona hasta que entre |

## Cierre 2026-12-27 (rama `claude/f1-cierre-ramas-20261227`)
destinos_vivos, destinos_de_enlaces y pantalla_baja: 26 pruebas en verde.
