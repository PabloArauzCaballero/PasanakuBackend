# Plan — REV-UX-1 móvil: auditoría UX/UI del ciclo central (app Flutter)

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend (solo `docs/trabajo/2026-12-01-revux1-movil/`) · Predecesor: ninguno
- Rama: `claude/mvp-revux1-movil` (base `dev` @ `da44e755`). Sin PR, sin merge.
- Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu · Destinataria de hallazgos: EJEC-3 («Cobrar mi turno»).
- Resultado observable: EJEC-3 y la orquestadora pueden leer `INFORME-UX.md` con hallazgos UX-M-NN
  ordenados por severidad, cada uno con pantalla, captura en `evidencia/`, regla violada y corrección
  concreta (componente/token), sobre las pantallas del ciclo central de `apps/movil` en `dev`.
- Kill-test: un hallazgo del informe sin captura en `evidencia/` que lo muestre, o una pantalla del
  alcance sin ninguna captura ni veredicto `BLOCKED` declarado → el informe no está hecho.

## Alcance
- IN (pantallas): alta/KYC (`/registro*`, `/ingreso`, portada), crear grupo (`/pasanaku/grupos/nuevo`),
  unirse (`/pasanaku/unirse-a-un-grupo`, `/g/:codigo`), detalle/inicio/sorteo (`/pasanaku/grupos/:id`,
  `/sorteo`), aportar (`/pasanaku/obligaciones/:id/aportar`), billetera/recarga.
- IN (método): Flutter 3.44.8 web (perfil) en Chromium/Playwright (un navegador), contra el simulado
  (`yarn dev:mock`, puerto 4010); anchos 360/390/768/1280; claro y oscuro; carga/vacío/error donde aplique;
  lectura de código solo para confirmar causa (token literal, semántica) de lo observado.
- OUT: modificar código de producto (prohibido por el encargo); dispositivo físico Android/iOS; lector
  de pantalla real (TalkBack/VoiceOver); «Cobrar mi turno» (lo construye EJEC-3); backoffice y web.
- Ambigüedades registradas:
  - A1: el simulado devuelve ejemplos del contrato, no estado coherente; algunas pantallas pueden no
    alcanzar todos los estados. Supuesto: se captura lo alcanzable y lo demás se declara `No cubierto`
    o se fuerza con un doble declarado (regla 65). Confirmar con la orquestadora si hace falta stack real.
  - A2: severidad. Supuesto: Bloqueante = impide completar el paso del ciclo o induce error de dinero;
    Alta = viola regla 95/91 o WCAG AA en el ciclo; Media = fricción/claridad; Baja = pulido.

## H1 — Informe UX del ciclo central móvil
**CA:** Dado `dev`, cuando EJEC-3 abre `INFORME-UX.md`, entonces encuentra hallazgos con ID, severidad,
pantalla, captura existente, regla violada y corrección concreta, ordenados por severidad.
**DoD:** `ls evidencia/*.png | wc -l` > 0 · cada ruta de captura citada en el informe existe (script de
chequeo) · REPORTE.md con avance primero · push a la rama.
**Estado:** EN CURSO (H1.S3.M2/M3 al cierre)

### H1.S1 — Entorno
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Instalar Flutter 3.44.8 | `flutter --version` dice 3.44.8 | `flutter --version` | HECHO (3.44.8, Dart 3.12.2) |
| H1.S1.M2 | Levantar el simulado en :4010 | responde HTTP | `curl ... localhost:4010` | HECHO (CORS `*`, 200 en rutas del contrato) |
| H1.S1.M3 | Compilar la app a web contra el simulado | build sale con 0 | `flutter build web --profile --no-web-resources-cdn ...` exit 0 | HECHO (`✓ Built build/web`) |

### H1.S2 — Capturas (un navegador, serial)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Capturas alta/KYC/ingreso | PNG por ancho y tema | `ls evidencia/alta-*` | HECHO |
| H1.S2.M2 | Capturas crear grupo y unirse | PNG por ancho y tema | `ls evidencia/crear-* evidencia/unirse-*` | HECHO |
| H1.S2.M3 | Capturas detalle/sorteo/aportar | PNG por ancho y tema | `ls evidencia/grupo-* evidencia/aportar-*` | HECHO |
| H1.S2.M4 | Capturas billetera/recarga + estados error/carga | PNG | `ls evidencia/billetera-*` | HECHO (estado de error/carga en detalle; recarga solo pantalla inicial) |
| H1.S2.M5 | Texto al 200 % y teclado/foco en pantallas clave | PNG | `ls evidencia/texto200-* evidencia/teclado-*` | HECHO |

### H1.S3 — Informe
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Escribir INFORME-UX.md | hallazgos con los 6 campos | script que verifica que cada captura citada exista | HECHO (49 citadas, 0 faltantes) |
| H1.S3.M2 | REPORTE.md + push | avance primera línea; push ok | `git push` exit 0 | TODO |
| H1.S3.M3 | Mensaje a la orquestadora | ≤25 líneas enviado | resultado de send_message | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Flutter web no reproduce plugins nativos (cámara, almacenamiento seguro) | Pasos KYC no alcanzables | Declarar `No cubierto` y auditar por código + pantalla previa |
| Simulado sin sesión real | Rutas protegidas redirigen | Ver si el simulado acepta login de ejemplo; si no, doble declarado |
| Semántica Flutter web solo con `ensureSemantics` | a11y en DOM incompleta | Habilitar semántica vía botón oculto de Flutter / `flt-semantics` |

## Desvíos registrados
- Se agregó un doble de red sintético (regla 65) porque el simulado devuelve límites 0 y valores de catálogo inválidos. Ver `evidencia/doble-de-red.js`.
- Para compilar hizo falta generar clientes Dart (`./gradlew generateOpenApiClients`), tokens (`yarn workspace @aportaya/tokens build` + copia a `diseno_flutter/lib/tokens`) y compilar con `--no-web-resources-cdn` (el CDN de CanvasKit no es alcanzable desde el navegador). Nada de eso se commitea.
