> **AVANCE: 6 / 10 — 60,0 %** (plan propio). Filas de origen: 5 de 9 cerradas HECHO (H10.S2.M1, M3, M5, H2.S1.M1, portar-atlas H1.S1.M4); 4 siguen A MEDIAS con causa (H10.S2.M2, M4, H6.S3.M8, recorrido-real-local H2.S2.M2).

# Reporte — dec3 alta-atlas: recorridos de la app contra el stack local

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec3-alta-atlas-20261209`
- Peldaño de evidencia: **VERIFIED** para M1, M3, M5, H2.S1.M1 y portar-atlas H1.S1.M4, **en la app compilada para web (Chromium), no en Android/iOS**; el cambio es solo documentación y evidencia (sin código de producto tocado).
- H6.S2.M3 es de Pablo: no se tocó. No hay decisión D1–D32 que afecte a estas filas.

## Qué se montó
Flutter 3.44.8 (el del CI) en `/opt/flutter-sdk`; stack local de `ensayo-ejec4/levantar.sh` (Postgres, Kafka, 8 servicios `UP`: `evidencia/stack.txt`); pasarela de ensayo con CORS `ensayo/proxy_cors.py`; `flutter build web --profile --dart-define=API=http://127.0.0.1:8090/api/v1` (`evidencia/build-web.txt`; `--release` rechaza `http` por diseño). Guiones Playwright en `ensayo/guiones/`. Cuentas y correos sintéticos. Sin Android SDK ni KVM: no hay AVD.

## Completado
| ID (origen) | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H10.S2.M1 | Sin sesión, 4 enlaces profundos internos terminan en la portada | `evidencia/h10-s2-m1.md` + capturas + trace | PASS (web) |
| H10.S2.M3 | 20 min 45 s abierta: sin expulsión; 401 a los ~16 min → `POST /sesion/refrescar` 200 → sigue | `evidencia/h10-s2-m3-registro.txt` + trace | PASS (web) |
| H10.S2.M5 | Cerrar sesión: ingreso en 0,8 s, `DELETE /sesion` 204, recarga → portada, cuenta B sin datos de A | `evidencia/h10-s2-m5.md` + capturas + trace | PASS (web) |
| H2.S1.M1 | Tabla pantalla·acción·texto·código·HTTP | `evidencia/h2-s1-m1-tabla.md` | PASS (web, identidad local) |
| H1.S1.M4 (portar-atlas) | Guía y botón de Perfil en 3 viewports × claro/oscuro | `evidencia/h1-s1-m4.md` + 10 capturas miradas | PASS (web) |

Nota en cada fila: «verificado en stack local; el recorrido en TEST lo hace el orquestador desde la Mac».

## A medias
### H10.S2.M4 — el candado
- Qué anda: 30 s fuera → sin candado; 70 s → candado «Saliste de la app un rato»; 5 min 30 s quieta → candado «Pasaron 5 minutos» (`evidencia/h10-s2-m4.md`).
- Qué no anda: «abrir en frío → candado» no ocurre en web porque `bloquearAlArrancar` retorna si `kIsWeb` (`apps/movil/lib/proveedores/bloqueo.dart`): es diseño, no defecto.
- Qué falta: la pata de arranque en frío y el desbloqueo biométrico en Android/iOS.
- Dónde quedó: solo docs; compila.
### H10.S2.M2 — alta completa
- Qué anda: portada → fase 1 → código del correo (200) → fase 2 con 5 láminas, hoja del escáner, «Frente, lista» (`evidencia/h10-s2-m2.md`).
- Qué no anda / falta: dorso, «De frente», perfiles, prueba de vida, «Usar esta foto igual», fase 3 (nombres, «Número de CI»), fase 4 contrato, subida y estado: exigen rostro y escáner nativo reales.
- Dónde quedó: solo docs.
### H6.S3.M8 — rendimiento en gama media
- BLOQUEADO (ENVIRONMENT): sin Android SDK/KVM. Simulación regla 65: no existe un doble válido de una medición de cuadros en hardware; Chromium con render por software no se presenta como sustituto. Falta `flutter run --profile` en un Android de gama media y `h6-rendimiento.png`.
### H2.S2.M2 (recorrido-real-local) — sin avance
- Qué anda: lo de antes (57 rutas × 6 roles, barrido de botones). Qué falta: servir el backoffice y recorrer rutas con parámetro, mutaciones y 3 viewports × claro/oscuro con doble revisión. No se empezó en esta sesión.

## Pendiente
Ninguna fila fuera de las anteriores. Lo que destraba: dispositivo Android/iOS con cámara (M2, M4 arranque, M8) y TEST (orquestador).

## Evidencia
`evidencia/LEEME.md`, `stack.txt`, `build-web.txt`, `h10-s2-m1.md`, `h10-s2-m2.md`, `h10-s2-m3-registro.txt`, `h10-s2-m4.md`, `h10-s2-m5.md`, `h2-s1-m1-tabla.md`, `h1-s1-m4.md`, registros de texto (`*.md`, `*.txt`).
- Artifact de capturas: **ninguno publicado**. Las capturas y trazas Playwright se tomaron y se miraron, pero la regla 40 vigente prohíbe versionarlas y esta sesión no puede adjuntarlas al PR ni publicar un artifact de CI; quedaron solo en el contenedor. Los guiones de `ensayo/guiones/` las regeneran contra el stack local. Los nombres `*.png`/`*.zip` citados en los `.md` de evidencia y en los planes no existen en el repo.

## No cubierto
Todo lo propio de dispositivo: cámara nativa, escáner de documentos, prueba de vida, push, biometría, rendimiento en gama media, intent Android. TEST. El backend de Pablo.

## Desvíos del plan
Se agregó la pasarela con CORS (el navegador bloquea la API sin ella) y se levantó el identidad local con `CODIGO_CORREO_FIJO` solo para el ensayo. H2.S2.M2 no se trabajó.

## Riesgos residuales y deuda (hallazgos, no corregidos por estar fuera de alcance)
1. `PUT /usuarios/verificaciones/correo/{id}/borrador` → 401 durante el alta: el borrador no se guarda en servidor.
2. Perfil → «Tu identidad»: un 404 de `/usuarios/{id}/verificacion` se muestra como «Revisá tu conexión» (texto engañoso; el caso es «sin registro»).
3. Tras cerrar sesión salen 2 peticiones en vuelo con 401 (`/usuarios/yo/perfil`, `/foto-de-perfil`); sin datos, pero ruido en consola.
4. En escritorio la hoja de la guía ocupa todo el ancho.
5. Las capturas no están publicadas (ver Evidencia): quien revise debe regenerarlas con los guiones.

## Decisiones y ambigüedades
Supuesto: la app web es evidencia válida de lógica de sesión/candado/alta-fase-1 pero no de lo nativo; por eso M4 y M2 quedan A MEDIAS. A confirmar con Pablo: si el arranque en frío debe también bloquear en web (hoy no).

> **dec6 (2026-12-10):** ver `../2026-12-10-dec6-atlas/REPORTE.md`: contratos de alta y kyc cerrados contra doble; esqueleto de carga en claro corregido; H10.S2.M4 y H6.S3.M8 siguen abiertas (dispositivo).
