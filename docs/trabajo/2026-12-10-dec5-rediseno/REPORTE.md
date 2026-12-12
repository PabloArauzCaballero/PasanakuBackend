> **AVANCE: 111 / 126 — 88,1 %.** (`plan_status.py`, plan 2026-10-21-rediseno-bancario; `A MEDIAS` cuenta como no hecha. Al inicio de la sesión: 104/126.)

# Reporte — dec5 rediseño bancario

- Fecha: 2026-12-10 · Rama: `claude/dec5-rediseno-20261210` (desde `pablo/tren-20261209` + merge de dec3-a y de `dev`) · Plan: [PLAN.md](./PLAN.md)
- Peldaño de evidencia: TESTED en suites completas (app `+2300 ~1`, diseño `+520`); VERIFIED visual en lo cerrado (capturas miradas, locales: el repo no versiona capturas); VERIFIED en web (6 recorridos Playwright, 0 errores de consola) y backoffice (39 e2e). Todo contra el simulado y datos sintéticos, no contra backend real.

## Completado
| ID (plan de fondo) | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H6.S2.M3 | «Crear grupo» en 3 pasos con `BarraDePasos`, aporte protagonista, atrás sin perder lo escrito y rechazo que lleva al paso del campo | `flutter test` de plan/pantalla/etapa/desborde | +7, +9, +7, +18; [evidencia](./evidencia/h6-tests-dirigidos.txt), 18 capturas |
| H6.S2.M7 | Momento del sorteo revelado escalonado, respeta reducir movimiento; sin «Turno 0 de 0» | `flutter test panel_sorteo_revelado_test turno_con_rueda_test` | +3, +6 |
| H8.S1.M4 | Los 64 goldens regenerados, mirados uno por uno; hallazgo de portada corregido | 16 hojas de contacto + suites | PASS |
| H8.S2.M2 | Peor caso: 342 capturas sin excepción + 15 pruebas de datos extremos | `scripts/test_capturas.sh` + `peor_caso_grupos_test` | PASS |
| H8.S2.M3 | Rúbrica final por flujo | `evidencia/revision-final.md` (en la carpeta de la sesión del plan de fondo) | escrita, con lo que no se miró |
| H8.S3.M1 | Recorrido web real en 3 viewports × 2 temas | `node recorrer_web.cjs dec5 …` | 6 × exit 0, [log](./evidencia/h8-s3-m1-recorrido-web.txt) |
| H8.S3.M2 | Backoffice con tokens nuevos | `yarn playwright test shell accesibilidad tableros-por-rol visual-bloqueos` | 3 + 36 passed |

Cambios de producto fuera de las filas, hallados al mirar y corregidos con prueba: portada (tarjeta cortada contra los botones → `DesvanecidoInferior`), `ItemPasanaku` (el estado partía «Participás» a 360 dp).

## A medias
### H6.S2.M8 — permuta/retiro
- Qué anda: retiro con hoja de confirmación; traspaso capturado (30 PNG) y mirado.
- Qué no anda: no hay comparación lado a lado con el «antes».
- Qué falta exactamente: las capturas «antes» (no versionadas; regenerarlas exige el árbol del 2026-10-21, cuyos contratos OpenAPI eran vacíos y no generan clientes Dart). Las tiene la máquina de Pablo.
- Dónde quedó: rama de esta sesión, compila, pruebas en verde.

### H9.S1.M1 — galería final
- Qué anda: galería de 7 pantallas (dec3-c).
- Qué falta: unir todas las capturas y publicarla; compartirla es decisión de Pablo (artifact privado). No se publicó nada nuevo.

### Otras filas A MEDIAS del plan de fondo (sin cambios hoy)
H5.S3.M1 (perfil en dispositivo; doble declarado ya cerrado), H6.S1.M3, H6.S2.M6 y H6.S2.M9 (dependen de que `nucleo-financiero`, `transparencia` y `aportes` expongan datos; los dobles de tres niveles ya existen), H6.S3.M3/M4 y H7.S1.M1 (`DECISION_REQUIRED` de Pablo/Cumplimiento), H6.S2.M10, H6.S3.M5, H6.S4.M6 (cámara real, splash y biometría: teléfono), H6.S4.M3 (operación de baja: decisión de negocio). Cada una conserva en el plan su qué anda / qué falta.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| ninguna microtarea en TODO | — | Los dos `TODO` que cuenta el plan son encabezados de hito/subtarea que siguen abiertos por las filas A MEDIAS |

## Evidencia
Índice en `evidencia/`: `h6-tests-dirigidos.txt`, `h8-s3-m1-recorrido-web.txt`, `gates-formato-analisis.txt`, `gates-python.txt`, `suite-diseno.txt`, `backoffice/` y `capturas/` (PNG locales, gitignored salvo goldens).
```text
$ flutter test -j 1 (apps/movil, tras merge de dev)
10:35 +2300 ~1: All tests passed!
$ flutter test test/a11y test/goldens test/unidad test/widget (packages/diseno_flutter)
01:09 +520: All tests passed!
```

## No cubierto
`./gradlew testBarrido`: BLOQUEADO por ENTORNO (jOOQ necesita Postgres en 127.0.0.1:5433 y no hay base en el contenedor: `Connection refused`). La rama no tiene diff de backend contra `dev` (`git diff origin/dev -- servicios sql buildSrc seeders` vacío), así que no hay superficie nueva que ese gate observe; queda sin correr, no en verde. `spotlessApply`: exit 0 sin diferencias.
Dispositivo real (cámara, biometría, hápticos, rendimiento, splash); `flutter run --profile`; las 6 variantes de cada pantalla no se miraron una por una (solo 360 oscuro peor caso, goldens y muestras); contra backend real nada (todo simulado); matriz de autorización negativa y backend: sin cambios, el gate `verificar_matriz_negativa.py` informa 104 huecos previos y ajenos.

## Desvíos del plan
El «antes» de traspaso no se pudo regenerar (ver arriba). `recorrer_web.cjs` estaba desactualizado y se arregló (etiqueta del código MFA, pestañas, espera de quietud del campo); se excluye del conteo de errores solo la imagen sintética `*.ejemplo.invalid`.

## Riesgos residuales
Flutter web pierde dígitos si se teclea durante el relevo de foco del campo OTP (visto con automatización a 120 ms por dígito; una persona rara vez lo alcanza, pero queda como riesgo en web). El umbral de 320 dp de `ItemPasanaku` es una decisión de diseño sin medida en teléfonos reales.

## Decisiones y ambigüedades
Se siguió el patrón del traspaso (`BarraDePasos` + `switch`) para el asistente. Sin D nueva de Pablo: las filas de decisión (D de biometría en ingreso, campos del registro, copy de errores AP-CU13/21/69, baja de cuenta) siguen `DECISION_REQUIRED` hacia Pablo.
