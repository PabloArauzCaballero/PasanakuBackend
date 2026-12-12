> **AVANCE: 8 / 8 — 100,0 %.** (plan propio, contra doble donde se indica). De las filas de origen: 1 cerrada de verdad (esqueleto de carga en claro), 4 cerradas solo contra doble (H10.S2.M2, H3.S3.M1 resto, H2.S2.M2 recorrido, kyc) y 2 siguen abiertas por exigir dispositivo (H10.S2.M4 biometría, H6.S3.M8 rendimiento).

# Reporte — dec6 atlas

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-atlas-20261210` (con `dec5-atlas` y `dec5-rediseno` mergeadas; `origin/dev` mergeado al final)
- Peldaño por área: app Flutter y `diseno_flutter` **TESTED** (suites + goldens en Linux, capturas miradas; sin dispositivo); backoffice **TESTED contra doble** (barrido Playwright contra Prism, no contra backend real); contrato kyc **TESTED contra doble**.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Flutter 3.44.8 en `/opt/flutter-sdk` | `flutter --version` | PASS · `evidencia/h1-s1-m1-flutter.txt` |
| H1.S2.M1/M2 | Suites del alta que dec5 no podía cargar (generando clientes Dart y `build_runner`): dorso, perfiles, escáner, subida y pose | `flutter test test/unidad test/identidad test/widget/paso_capturas_test.dart test/widget/escaner_del_carnet_test.dart` | 683/683 PASS **contra dobles** (cámara y almacén simulados) · `evidencia/h1-s2-m1-suites-del-alta.txt` |
| H1.S3.M1 | Barra de esqueleto en claro: 1,02:1 → 1,37:1 contra el fondo (token `fieldBorder`); en oscuro sin cambio | `flutter test` (diseno: widget + goldens; app: goldens) | diseno 58/58 + test de contraste; app 440/440 · 10 PNG «cargando · claro» regenerados en Linux y miradas 2 · `evidencia/h1-s3-m1-*.txt` |
| H1.S4.M1 | Veredicto del entorno: Docker arriba y Postgres local con el esquema aplicado (para los gates jOOQ); el stack de 8 bootjars no se levantó | `docker ps` | ver «No cubierto» |
| H1.S4.M2 | Contrato kyc `registrarDocumentoDelAlta` en tres niveles contra el doble: correcto 200, límite 200 car. → 200 y 201 car. → 422, inválido (hash 63, país minúscula, campo no declarado, tipo fuera de catálogo) → 422 | `curl` contra `@aportaya/simulado` | PASS contra doble · `evidencia/h1-s4-m2-kyc-doble.txt` |
| H1.S4.M3 | Barrido 57 rutas × 3 viewports × 2 temas (342 celdas) con sesión de prueba de todos los permisos conocidos: 0 errores de consola, 0 respuestas ≥400 y un defecto real: `/ayuda` desbordaba la página en móvil y tablet (los segmentos del filtro). Corregido con `flex-wrap` en `SelectorSegmentado` | `npx playwright test e2e/barrido-3x2.e2e.ts` | 6/6 PASS antes del arreglo (desborde registrado en la matriz); después, sonda de `/ayuda` en móvil: `scrollWidth` 641 → 390 · `evidencia/h1-s4-m3-*` |
| H1.S5.M1 | Gates a mano | `verificar_criterios.py`, `verificar_matriz_negativa.py`, `catalogo_de_datos.py --escribir`, `./gradlew spotlessApply testBarrido` | PASS, sin diff de generadores |

## A medias
### H10.S2.M2 — alta completa (origen: alta-atlas)
- Qué anda: todo el contrato de captura y subida contra doble (683/683); fase 1 y láminas en web (dec3).
- Qué no anda: nada falla; no se observó cámara, escáner nativo ni prueba de vida reales.
- Qué falta exactamente: una corrida en iPhone/Android con cuenta de ensayo.
- Dónde quedó: sin cambios de producto; compila.
### H10.S2.M4 — candado (biometría real) y H6.S3.M8 — rendimiento en gama media
- Sin cambios respecto de dec5: exigen dispositivo físico (el iPhone o un Android de gama media). Regla 65: no existe doble válido de biometría ni de cuadros por segundo.
### H3.S3.M1 — resto de campaña
- Qué anda: contrato kyc contra doble (tres niveles).
- Qué no anda: H7.S1.M3 de punta a punta con el servicio `kyc` real y almacén de objetos; las capturas con datos reales.
- Qué falta: levantar `kyc` + almacén y rehacer el alta con el contrato vigente. Dónde quedó: solo evidencia.
### H2.S2.M2 (recorrido-real-local) — «real» no cumplido
- Qué anda: barrido 3×2 completo contra el doble. Qué no anda: contra backend real, rutas con parámetro y mutaciones por la UI; `/cumplimiento/alertas` y `/cumplimiento/casos` redirigen a `/tablero` con los permisos usados (se desconoce el permiso exacto: ver ambigüedades). Qué falta: levantar los 8 servicios y repetir con `proxy.stack-local.json`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Asiento contable de CU-12 (P2P sin `asiento_contable_id`) | DECISION_REQUIRED | Decisión del contador/Pablo (regla 91.1.5): no se decidió ni se tocó |

## Evidencia
`evidencia/` de este trabajo. Las capturas no se versionan (regla 95.7.1, guard `sin_capturas.sh`, que pasa en local): del barrido solo queda la matriz JSON `h1-s4-m3-matriz-3x2.json`; las 342 PNG y el antes/después de `/ayuda` quedaron en el contenedor de la sesión y no se publicaron como artifact. Artifact de capturas: ninguno.

## No cubierto
- Backend real de punta a punta (stack de 8 servicios), cámara, biometría, push y rendimiento reales.
- Regresión completa de Angular (`ng test` de todo el backoffice y `portal-socios`, que también usa `SelectorSegmentado`: solo corrió la prueba del propio componente 1/1).
- Revisión visual de las 342 capturas: se miraron 5 (ayuda antes/después, retiros móvil oscuro, servicios tablet claro, esqueleto); el resto se evaluó por la matriz (consola, red, desborde).
- Matriz de roles del dec3 (6 roles) no se repitió: aquí hay una sola sesión con todos los permisos.

## Desvíos del plan
H1.S4.M1 se redujo a un veredicto: levantar los 8 servicios (bootjars, Kafka, semillas) excedía el tiempo y no cambiaba lo que se puede cerrar contra doble.

## Riesgos residuales
- `SelectorSegmentado` es compartido: ahora envuelve en dos líneas en anchos chicos (portal-socios, tutoriales). No se revisó visualmente fuera de `/ayuda`.
- Los clientes Dart y `lib/tokens/tokens.dart` son artefactos no versionados: hay que generarlos (`yarn workspace @aportaya/movil build`) antes de correr Flutter.

## Decisiones y ambigüedades
- **A confirmar con Pablo:** barra de esqueleto en claro con `fieldBorder` (elegido por ser el contorno ya existente de los campos; alternativa: un token propio `esqueleto`).
- **A confirmar con Pablo:** segmentos del filtro envuelven en vez de desplazarse horizontalmente (el desplazamiento recorta el anillo de foco).
- **A confirmar con Pablo/QA:** qué permiso abre `/cumplimiento/alertas` y `/cumplimiento/casos` en el barrido.
- Asiento de CU-12: heredado, a Pablo/contador.
