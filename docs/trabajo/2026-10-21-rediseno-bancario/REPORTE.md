> **AVANCE: 102 / 126 — 81,0 %.** (`plan_status.py`, 2026-12-09, tras fusionar dev con dec3-rediseno-a y las demás sesiones; `A MEDIAS` cuenta como no hecha)

# Reporte — Rediseño bancario de la app móvil (corte intermedio)

- Fecha: 2026-10-21 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/rediseno-bancario` (base `dev`)
- Peldaño de evidencia alcanzado (regla 30): **TESTED** en paquete y app; **prueba visual** de Inicio,
  Grupos, Mi estado y Perfil con fuentes reales (`evidencia/intermedio-h4`, `despues` (interino)).
  **No VERIFIED**: no se recorrió ninguna pantalla nueva en runtime contra backend con consola y red.
- Este reporte es de un corte intermedio: el trabajo sigue. El plan es el estado durable.

## Lo que pidió la persona usuaria y cómo se entiende hoy
Pidió que la app se vea como una app bancaria (referencia: Meru y hermanas), con capturas de todo el
trabajo, motion design, Apple design y las mejores skills de animación, más skills de diseño
mobile UX/UI. Después marcó que **varias pantallas «seguían igual»**. La crítica
`evidencia/roast-pantallas-hoy.md` le da la razón: hasta H4 cambié color y piezas, no la composición.
Desde ahí se reordenó el plan (H6 antes de terminar H4/H5), pantalla por pantalla.

## Completado
Solo lo que tiene CA y DoD con salida pegada. Detalle y comandos por hito en `evidencia/*.txt`.

| ID | Qué se logró | Evidencia | Resultado |
|---|---|---|---|
| H0.S1.M1 | Instalar Flutter 3.44.8 en `/opt/flutter` | ver `evidencia/` de su hito | PASS |
| H0.S1.M2 | Generar los tokens | ver `evidencia/` de su hito | PASS |
| H0.S1.M3 | Resolver dependencias de la app y el paquete | ver `evidencia/` de su hito | PASS |
| H0.S1.M4 | Fijar la línea base de calidad | ver `evidencia/` de su hito | PASS |
| H0.S2.M1 | Cargador de fuentes reales para tests (`test/capturas/fuentes.dart`) | ver `evidencia/` de su hito | PASS |
| H0.S2.M2 | Matriz de viewport × tema (`test/capturas/matriz.dart`) | ver `evidencia/` de su hito | PASS |
| H0.S2.M3 | Datos sintéticos declarados por pantalla (`test/capturas/datos_sinteticos.dart`) | ver `evidencia/` de su hito | PASS |
| H0.S2.M4 | Inventario de pantallas del arnés (lista cerrada contra las rutas) | ver `evidencia/` de su hito | PASS |
| H0.S2.M5 | Recorrido web con Playwright (`herramientas/capturas-web/`) | ver `evidencia/` de su hito | PASS |
| H0.S2.M6 | Grabador de movimiento (video de Playwright más extracción de cuadros con ffmpeg) | ver `evidencia/` de su hito | PASS |
| H0.S2.M7 | Generador de galería `scripts/galeria_capturas.mjs` | ver `evidencia/` de su hito | PASS |
| H0.S3.M1 | Entrada: portada, tour (4), ingreso, MFA | ver `evidencia/` de su hito | PASS |
| H0.S3.M2 | Alta y KYC: registro (6 pasos), pautas, cámara, prueba de vida, subida, estado, contrato,  | ver `evidencia/` de su hito | PASS |
| H0.S3.M3 | Billetera: inicio, recargar, retirar, transferir, extracto | ver `evidencia/` de su hito | PASS |
| H0.S3.M4 | Grupos: mi estado, puntaje, nuevo, pedir cupo, invitar (+número), solicitudes, retiro, tra | ver `evidencia/` de su hito | PASS |
| H0.S3.M5 | Perfil: perfil, verificación, dispositivos, verificación profunda, contraseña, baja | ver `evidencia/` de su hito | PASS |
| H0.S3.M6 | Notificaciones, ayuda, candado, splash, pantallas de bloqueo y configuración inválida | ver `evidencia/` de su hito | PASS |
| H0.S3.M7 | Componentes: el catálogo Widgetbook completo por nivel | ver `evidencia/` de su hito | PASS |
| H0.S3.M8 | Revisión del «antes» con la rúbrica `ui-quality-review`, con la lista de problemas por pan | ver `evidencia/` de su hito | PASS |
| H1.S1.M1 | Contexto de producto (`.agents/product-marketing.md`, skill `product-marketing`): audienci | ver `evidencia/` de su hito | PASS |
| H1.S1.M2 | Guía de voz y microcopy (`copywriting` + `copy-editing` + `ux-writing-microcopy`): glosari | ver `evidencia/` de su hito | PASS |
| H1.S1.M3 | Mapa de psicología aplicada (`marketing-psychology`): confianza, transparencia del pozo, p | ver `evidencia/` de su hito | PASS |
| H1.S2.M1 | Lámina de dirección de arte: paleta, tipos, sombras, radios, íconos e Inicio en alta fidel | ver `evidencia/` de su hito | PASS |
| H1.S2.M2 | ADR-053 «Rediseño bancario»: decisiones de paleta, tipografía, íconos, navegación y efecto | ver `evidencia/` de su hito | PASS |
| H1.S2.M3 | Confirmación de A1–A7 con la persona | ver `evidencia/` de su hito | PASS |
| H2.S1.M2 | Roles nuevos: `heroInicio`, `heroFin`, `heroTexto`, `heroTexto2`, `halo`, `vidrio`, `vidri | ver `evidencia/` de su hito | PASS |
| H2.S1.M3 | Rol de acción según A2 | ver `evidencia/` de su hito | PASS |
| H2.S2.M1 | Elevación en 4 niveles con sombra en 2 capas (`e1` fila, `e2` tarjeta, `e3` héroe, `e4` ho | ver `evidencia/` de su hito | PASS |
| H2.S2.M2 | Radios: agregar `r2xl` 28 y la regla de anidado (interior = exterior − padding) | ver `evidencia/` de su hito | PASS |
| H2.S3.M1 | Tipografía: `Tipo.saldo` (Bricolage 44/700, tabular, −2 % de tracking), `tituloPantalla` ( | ver `evidencia/` de su hito | PASS |
| H2.S4.M1 | Movimiento: tokens de resorte (`resorteSuave`, `resorteRapido`, `resorteRebote`) y escalon | ver `evidencia/` de su hito | PASS |
| H2.S5.M1 | Efecto sobre la web (A3): capturar la web antes y después del cambio de tokens | ver `evidencia/` de su hito | PASS |
| H3.S1.M1 | `CardTheme`: sin borde en claro, elevación `e2`, radio `r2xl` | ver `evidencia/` de su hito | PASS |
| H3.S1.M2 | `AppBarTheme` → estilo cabecera grande, transparente y con desenfoque al desplazar | ver `evidencia/` de su hito | PASS |
| H4.S1.M1 | `Boton`: altura 56, radio píldora, variantes primario/secundario/fantasma/peligro/urgencia | ver `evidencia/` de su hito | PASS |
| H4.S1.M2 | `BotonIcono` circular de 44/56 con contenedor tintado | ver `evidencia/` de su hito | PASS |
| H4.S2.M4 | `FilaDeMovimiento`: avatar por tipo, monto con signo y color + ícono, y subtítulo con hora | ver `evidencia/` de su hito | PASS |
| H4.S3.M1 | `EncabezadoDeSaldo` vuelve a usar la tarjeta héroe | ver `evidencia/` de su hito | PASS |
| H5.S3.M4 | **Agregada en H0.S1.M4 (bug de la línea base):** el candado se resincroniza cuando «reduci | ver `evidencia/` de su hito | PASS |
| H6.S4.M7 | Shell: barra flotante y, si A6 = sí, pestaña central QR | ver `evidencia/` de su hito | PASS |
| H6.S4.M8 | **Agregada en H0.S2.M5 (bug real):** desde otra rama, la pestaña «Movimientos» llama a `go | ver `evidencia/` de su hito | PASS |

Además, fuera del conteo del plan: skills instaladas y leídas (marketing y redacción de
coreyhaines31, `mobile-app-ui-design`, `fintech-ux`, `roast-my-ui`), con procedencia en
`.claude/skills/README.md`; ADR-053; galería y lámina publicadas como artefactos.

## Cierre 2026-12-08 (rama `claude/cierre-rediseno-bancario-20261208`, base `origin/dev`)

Peldaño: `TESTED` para H8.S1/H8.S2.M1 (gates corridos con salida pegada); `WRITTEN` para los documentos (H5.S1, H7.S3.M1, H9.S1.M4), que no tienen superficie ejecutable. **Ninguna microtarea visual pasó a HECHO**: sus DoD piden capturas miradas o MP4, y este turno no los produjo (el CI de este repo además prohíbe versionar capturas nuevas: `scripts/ci/sin_capturas.sh`).

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H5.S1.M1 | Auditoría de movimiento (23 decisiones, 17 flujos) | `git grep` de cada pieza en `apps/movil/lib` | `evidencia/movimiento/oportunidades.md` |
| H5.S1.M2 | Glosario de los 28 miembros de `Movimiento` | `git grep -lE "Movimiento\.<nombre>\b"` | `evidencia/movimiento/glosario.md` (halló: `pasoEscalonado` sin uso por nombre; `resorteConImpulso` solo en test) |
| H5.S3.M3 | Háptico solo por el puerto | `git grep HapticFeedback apps/movil/lib/pantallas` | exit 1, vacío (`evidencia/h5-s3-m3-haptica.txt`) |
| H7.S3.M1 | 5 ideas de crecimiento, propuesta | — | `evidencia/crecimiento.md` |
| H8.S1.M1 | Analyze y format | `dart analyze --fatal-infos`; `dart format --set-exit-if-changed lib test` (diseno y movil) | «No issues found!», 0 cambios |
| H8.S1.M2 | Gate de frontend | `python3 scripts/verificar_frontend.py movil` / `diseno` | OK en todas las reglas |
| H8.S1.M3 | Tests de ambos paquetes | `flutter test -j 1` | movil `+2024 ~1`, exit 0; diseno `+288`, sin fallos |
| H8.S2.M1 | Accesibilidad automática | `flutter test test/a11y` | diseno `+16`, movil `+6` |
| H9.S1.M4 | Checklist de teléfono real | — | abajo |

Clasificación de lo que no estaba verde al empezar (regla 80.4):
- `test/capturas` de `diseno_flutter` (16 «fallos»): **TEST por diseño**, no producto. Son generadores de capturas («NO son goldens de comparación», cabecera del archivo) y fallan sin `--update-goldens`. No se corrieron en el cierre.
- 1 `skip:` en `apps/movil/test/e2e_local/cliente_refresco_backend_test.dart:93`: ya existía; no lo toqué (regla 00.3).
- `dart analyze` de `apps/movil` daba 868 errores en un árbol limpio: **ENVIRONMENT** (clientes Dart generados y gitignorados). Se resolvió con `./gradlew generateOpenApiClients --no-parallel` + `apps/movil/scripts/generar-clientes.sh`; no se versionó nada de eso.

Triage de lo que sigue abierto (sin cambiar estado; hay 22 A MEDIAS y 50 TODO + 1 DESCARTADO):
- Verificados por código como ya existentes parcialmente: `TecladoNumerico` (`moviles/teclado_numerico.dart`), `CelebracionDeExito` (solo en el alta), `ChipEstado` (ícono + texto + tono; el punto por omisión es el mismo en los 6 tonos, así que H4.S1.M5 todavía distingue tono solo por color), `AparicionEscalonada` en Inicio.
- `AvataresApilados` y `HojaDeConfirmacion` genérica: no existen en `diseno_flutter` (solo hojas de la tienda en `pantallas/alianzas`).
- `2026-10-28-movil-rediseno-conversion` tocó portada y alta (H6.S3.M1, M4) pero no las reemplaza: el rediseño visual de esas pantallas sigue en este plan. No se descartó ninguna microtarea; **ninguna quedó «superada; confirmar con Pablo»** porque no hay un trabajo posterior que cubra su DoD.
- Sin triage individual con DoD ejecutado: las TODO de H3.S1.M4-M5, H4.S1.M3-M7, H4.S2.M1/M5, H4.S3.M2/M5-M8, H5.S2.M2/M3/M5/M6/M8/M9, H5.S3.M1/M2, H6.S2.M3-M10, H6.S3.M2/M5, H6.S4.M2-M4/M6, H7.S1-S2, H8.S1.M4, H8.S2.M2-M3, H8.S3, H9.S1.M1-M3. Todas exigen captura o video mirado y/o una decisión visual (A1–A12 del plan), no un doble por contrato (regla 65 no aplica: no falta ningún colaborador, falta producir y mirar la evidencia).

### Checklist en teléfono real (H9.S1.M4)
Lo que el contenedor no puede probar; marcar en un teléfono con el APK de test:
1. Cámara y prueba de vida: guías del óvalo y del documento, los tres estados de permiso (pedido, denegado, bloqueado).
2. Biometría: botón en ingreso y candado; qué pasa al cancelar.
3. Hápticos: aporte confirmado (`mediumImpact`), selección en listas y teclado.
4. Rendimiento: scroll de Inicio y movimientos a 60 fps en un equipo de gama media; sin calentamiento tras 2 min.
5. Barra flotante y píldora con resorte al cambiar de pestaña, con «Reducir movimiento» activado y desactivado.
6. Tamaño de letra al 200 % en Inicio, recargar y retirar.
7. Modo oscuro y claro en cada pantalla raíz, y rotación bloqueada.
8. Teclado en pantalla: que el titular de ingreso se corra y el botón principal siga visible.

## A medias
### H3.S1.M3 — `BottomSheetTheme`, `DialogTheme` y `SnackBarTheme` en el lenguaje nuevo
- (código y tests en verde; faltan las capturas de hoja y diálogo, que salen del catálogo en H4.S3.M8)

### H4.S1.M9 — Iconografía: agregar `lucide_icons_flutter: 3.1.20` (con ADR-053), mapa único `I
- (anda: dependencia fijada, `IconosDeMarca` con 22 sustantivos, fuente cargada en las capturas; falta: barrido de los 91 `Icons.` que quedan en `apps/movil/lib` y la lista de excepciones)

### H4.S2.M2 — `TarjetaSaldo` → tarjeta héroe (degradado, ruido, ojo, chips y brillo al tocar)
- (anda: la tarjeta héroe con degradado, brillo radial, ojo que oculta y chips, en `EncabezadoDeSaldo`; falta: ruido de textura, brillo al tocar con su MP4 y resolver A9 con `TarjetaSaldo`)

### H4.S2.M3 — `AccionesRapidas` → círculos de 56 dp con etiqueta y entrada escalonada
- (anda: círculos de 56 dp con la acción destacada en verde sólido, test de roles; falta: entrada escalonada y su MP4, que dependen de H5)

### H4.S2.M7 — `Alerta`, `Seccion`, `Pestanas`, `BarraDePasos`, `ChipsDeFiltro`, `TarjetaKPI` y
- (anda: BotonDeCabecera en círculo, píldora de pestañas; falta Alerta, Seccion, Pestanas, BarraDePasos, ChipsDeFiltro, TarjetaKPI y RielDeTurnos)

### H4.S3.M3 — `EstadoVacio`, `EstadoError` y `EstadoDePantalla` con ilustración, título, expli
- (anda: EstadoVacio con círculo de marca, título, ícono propio y acción, y EstadoDePantalla lo propaga; falta: EstadoError con el mismo tratamiento y las capturas de los tres estados × 2 temas)

### H4.S3.M4 — `BarraPestanas` flotante de vidrio con indicador en píldora con resorte (más pes
- (anda: cápsula flotante con píldora que crece, QR central levantado, etiquetas del mismo tamaño y test; falta: indicador que se desliza con resorte entre pestañas y su MP4 normal/reducido, que van con H5)

### H5.S2.M4 — Indicador de pestaña con resorte
- (anda: una sola píldora que se desliza con resorte crítico (k 322, c 35,9), interrumpible, y llega de una vez con movimiento reducido; 3 tests con mutante y 28 cuadros en `evidencia/movimiento/barra`; falta: el MP4 normal/reducido que pide el DoD)

### H6.S1.M1 — `/billetera/inicio`
- (anda: cabecera con Ayuda y avisos en círculos, héroe, acciones, vacío de pasanakus con crear/entrar y últimos movimientos con la fila nueva; falta: tarjeta «próximo aporte» (A11) y carrusel de grupos)

### H6.S1.M2 — `/billetera/recargar`
- (anda: cabecera única con volver (se corrigió el título duplicado), monto grande centrado con atajos y estado de espera honesto con etapas (91.3); falta: teclado propio y QR en tarjeta)

### H6.S1.M3 — `/billetera/retirar`
- (anda: monto grande y confirmación «instruido» con etapas y monto neto; falta: cuenta destino enmascarada en tarjeta y aviso de enfriamiento, que dependen de CU-18)

### H6.S1.M4 — `/billetera/transferir`
- (anda: cabecera única, monto grande y confirmación; falta: contacto con avatar y hoja de confirmación con resumen)

### H6.S2.M1 — `/pasanaku/mi-estado`
- (anda: título grande, tarjeta de grupo con la cifra por período, tarjeta de aporte con cada cifra nombrada y restricción como alerta; falta: acción de pago en la alerta (A11) y el resumen de compromisos de todos los grupos)

### H6.S2.M9 — `/obligaciones/:id/aportar`
- (anda: importe fijo como cifra protagonista, canales en chips con ícono, «Aportar» en naranja de urgencia y confirmación en palabras con el estado de la obligación; falta: desglose del cobro, celebración y espera honesta con webhook)

### H6.S3.M1 — `/portada`
- (anda: banda verde de marca a sangre con el sello y la palabra, promesa y garantías, puertas abajo; falta: mostrar la tarjeta héroe como vista previa, revisar el copy con `copywriting` y el recorrido web)

### H6.S3.M3 — `/ingreso`, `/identidad/mfa`
- (anda: ingreso con banda de marca verde, logo, saludo y titular que se corre con el teclado; falta: MFA con celdas nuevas y biometría como botón destacado)

### H6.S3.M4 — `/registro` (6 pasos)
- (anda: cabecera de fase con jerarquía real: eyebrow de marca, título grande y barra más gruesa; falta: fricción mínima según `signup`, ayuda en contexto y los seis pasos rediseñados)

### H6.S3.M6 — Estado, contrato y bienvenida
- (anda: estado de verificación ×5 con círculo de tono, etapas Recibido/En revisión/Listo y caso, y bienvenida con tarjeta verde y pasos numerados; falta: checklist de activación con primer grupo y primera recarga (`onboarding`) y contrato)

### H6.S4.M1 — `/identidad/perfil`
- (anda: tarjeta de verificación con escudo y chip de estado con tono, correo, lista agrupada con íconos, cerrar sesión secundario y «Dar de baja» como fila roja al final; falta: avatar/nombre de la persona (el contrato solo trae el correo) y nivel KYC en escalera)

### H6.S4.M5 — `/soporte/ayuda`
- (anda: solo el tutorial recomendado lleva la acción principal; falta: buscador y temas en tarjetas, A12)

## Pendiente
Sin empezar (`TODO`): H3.S1.M4, H3.S1.M5, H4.S1.M3, H4.S1.M4, H4.S1.M5, H4.S1.M6, H4.S1.M7, H4.S1.M8, H4.S2.M1, H4.S2.M5, H4.S2.M6, H4.S3.M2, H4.S3.M5, H4.S3.M6, H4.S3.M7, H4.S3.M8, H5.S1.M1, H5.S1.M2, H5.S2.M1, H5.S2.M2, H5.S2.M3, H5.S2.M5, H5.S2.M6, H5.S2.M7, H5.S2.M8, H5.S2.M9, H5.S3.M1, H5.S3.M2, H5.S3.M3, H6.S1.M5, H6.S2.M2, H6.S2.M3, H6.S2.M4, H6.S2.M5, H6.S2.M6, H6.S2.M7, H6.S2.M8, H6.S2.M10, H6.S3.M2, H6.S3.M5, H6.S4.M2, H6.S4.M3, H6.S4.M4, H6.S4.M6, H7.S1.M1, H7.S1.M2, H7.S2.M1, H7.S2.M2, H7.S2.M3, H7.S2.M4, H7.S3.M1, H8.S1.M1, H8.S1.M2, H8.S1.M3, H8.S1.M4, H8.S2.M1, H8.S2.M2, H8.S2.M3, H8.S3.M1, H8.S3.M2, H9.S1.M1, H9.S1.M2, H9.S1.M3, H9.S1.M4.
Sin bloqueos externos. Lo abierto son decisiones de negocio (ver Decisiones) y el resto del plan.

## Evidencia
- `evidencia/h4-s2-s3-inicio.txt`, `h4-s2-m4-fila.txt`, `h4-s3-m4-h6-s4-m7-barra.txt`,
  `h6-s2-m1-grupos.txt`, `h6-s4-m1-perfil.txt`: comandos, salidas y clasificación de rojos.
- `evidencia/revision-goldens.md`: cada lote de goldens regenerado y mirado (más de 400 imágenes),
  con hallazgos G1–G6.
- `evidencia/roast-pantallas-hoy.md`: la crítica con 8 arreglos ordenados por impacto.
- `evidencia/antes/` (1344 capturas), `intermedio-h4/`, `despues/`, `componentes/`.
- Última pirámide corrida (apps/movil): `dart analyze --fatal-infos` limpio; `flutter test test/unidad
  test/widget test/contrato test/identidad test/pasanaku test/a11y` → **+774 verde**; `test/goldens`
  → **+274 verde**. Paquete: **+158 verde** (unidad, widget, a11y, goldens). Tokens: vitest 15/15.
  `verificar_frontend.py movil` y `diseno`: TODO OK.
- Línea base: en `dev` (7752e1b) los 274 goldens de la app y los 18 del paquete pasaban en Linux; toda
  diferencia de píxeles posterior viene del rediseño.

## No cubierto
- Ninguna pantalla nueva se recorrió en runtime contra backend/mock con consola y red (peldaño 5).
- Lector de pantalla real y TalkBack; contraste calculado de las superficies nuevas fuera de las ya
  probadas por `roles-contraste`.
- Movimiento: no hay ningún MP4. Hay una animación nueva (píldora de la barra con resorte) con 28 cuadros y
  test con mutante; el resto de H5 (entrada escalonada, rodillo, hojas con gesto, celebración) sin empezar.
- Pantallas sin rediseñar a fondo: MFA, los seis pasos del alta, KYC y cámara, extracto, mi puntaje, crear grupo,
  invitar, solicitudes, pedir cupo, sorteo, transparencia, retiro del grupo, permuta, reclamo, notificaciones.
- Web y backoffice Angular: solo capturas de los tokens (H2.S5.M1); sin regresión completa.
- Los goldens se regeneraron en Linux, la plataforma del CI; los de macOS dependen de `goldens-macos.yml`.
- `dispositivos` e iOS/Android reales: no probados.

## Desvíos del plan
- Reorden: H6 pantalla por pantalla antes de terminar H4/H5 (pedido de la persona usuaria).
- `TarjetaSaldo` quedó solo en el catálogo; la tarjeta héroe vive en `EncabezadoDeSaldo` (A9).
- La fila de movimiento de la app dejó de tener su propia versión y usa la del paquete.
- Se agregó el token `tipo.pestana` a `tokens.json` y a su espejo CSS (el gate rechazó un literal).

## Riesgos residuales y deuda
- Muchos goldens cambiaron: dependen de mirarlos, no solo de pasar. Cada lote quedó revisado en
  `revision-goldens.md`, pero 400+ imágenes no se revisan a ojo con la misma calidad.
- Cuatro hallazgos preexistentes sin arreglar (G1, G2, G3, G5), asignados a su pantalla en H6.
- Incidente de proceso: un reemplazo mal armado inundó un archivo nuevo; se recuperó exacto y se verificó
  (ver `h4-s3-m4-h6-s4-m7-barra.txt`).

## Decisiones y ambigüedades
Resueltas por la persona usuaria (delegó en «lo más recomendado»): A1, A2, A3, A4, A6.
Abiertas, con supuesto tomado y a quién confirmarla:
- **A5** nombre visible «Aporteo» vs «AportaYa» → Pablo.
- **A7** bases de goldens en Linux; las de macOS por `goldens-macos.yml` → Pablo.
- **A8** «Transferir» no se expone entre las acciones de Inicio (toca la regla 91.5) → Pablo.
- **A9** `TarjetaSaldo` duplicada por `EncabezadoDeSaldo`; supuesto: retirarla → Pablo.
- **A10** el contrato de movimientos solo trae `sentido`, no el tipo; la fila no adivina → dueño de `nucleo-financiero`.
- **A11** pagar desde «Estado de tu aporte» necesita el id de la obligación, que el estado no trae → dueño de `aportes`.

## Procesos
Al cerrar este corte no queda ningún proceso en segundo plano: servidor mock (puerto 4010) y servidor
web (8080) detenidos y puertos verificados libres.

## Cierre de la sesión de hitos pares (2026-12-08)

Alcance: solo hitos pares (H4, H6, H8; H0 y H2 ya estaban cerrados). Los impares son de otra rama.

**Entorno.** Flutter 3.44.8 instalado a mano en este contenedor; los clientes Dart de `apps/movil` se
generaron con `./gradlew generateOpenApiClients` y `scripts/generar-clientes.sh`. **No hay Docker** (el
demonio no existe), así que no se regeneraron goldens ni se grabó ningún MP4. En este contenedor los
goldens existentes también fallan por fuentes (16 + 4, incluidos los que no toqué): clase `ENVIRONMENT`.

| ID | Qué quedó escrito y probado | Evidencia |
|---|---|---|
| H4.S1.M3 | `decimalesDiscretos` en `Monto`/`MontoQueSube` y `MontoConRodillo` | `evidencia/h4-s1-m3-monto.txt` |
| H4.S2.M3 | entrada escalonada de `AccionesRapidas`, activa en la billetera | `evidencia/h4-s2-m3-acciones-escalonadas.txt` |
| H4.S2.M5 | `ItemPasanaku` como tarjeta de grupo (rueda, avatares apilados) | `evidencia/h4-s2-m5-tarjeta-de-grupo.txt` |
| H4.S3.M2 | encabezados de día fijos en `ListaDeMovimientos` | `evidencia/h4-s3-m2-encabezados-fijos.txt` |
| H4.S3.M3 | `EstadoError` con círculo, título y acción | `evidencia/h4-s3-m3-estado-error.txt` |
| H4.S3.M5 | `HojaDeConfirmacion` con banda elástica y cierre controlado | `evidencia/h4-s3-m5-hoja.txt` |
| H4.S3.M6 | confeti de aporte (≤ 900 ms, apagado con reducir movimiento) | `evidencia/h4-s3-m6-m7-celebracion-teclado.txt` |
| H4.S3.M7 | `TecladoNumerico` circular con háptico de selección | idem |
| H6.S4.M4 | bandeja agrupada por día con no leídas en palabras | `evidencia/h6-s4-m4-bandeja.txt` |

Regresión: `packages/diseno_flutter` 319 pruebas sin goldens en verde; `apps/movil` (`test:front`) 1420 en
verde tras ajustar dos pruebas de expectativa (`evidencia/regresion-app-movil-tanda-h4-pares.txt`).

**No cubierto.** MP4 de rodillo, escalonado, hoja, confeti y encabezados; goldens y capturas en tres
viewports y dos temas de todo lo anterior; ningún llamador usa aún `decimalesDiscretos`, el rodillo ni
el confeti; recorrido en TEST/dispositivo (falta solo la corrida en TEST/dispositivo (Mac de Pablo)).

**Sin tocar en esta sesión (siguen sin empezar o a medias).** Pares: H4.S1.M6, H4.S1.M9, H4.S2.M2,
H4.S2.M6, H4.S2.M7, H4.S3.M4, H4.S3.M8, la mayor parte de H6 (S1, S2, S3, S4 salvo M4) y H8.
Motivo: el tiempo de la sesión se fue en levantar el entorno (Flutter, clientes OpenAPI) y en las nueve
filas de arriba; no hay bloqueo de negocio. Siguiente paso: una sesión con Docker para goldens y MP4.

**Decisiones y ambigüedades.** (1) `decimalesDiscretos` queda opt-in para no mover los goldens
existentes sin poder regenerarlos; confirmar con Pablo si pasa a ser el valor por defecto. (2) Dos
pruebas de `apps/movil` se ajustaron a un cambio pedido por el plan (ícono propio, escalonado); no se
debilitó ninguna aserción.
## Sesión impl-A, hitos impares (2026-12-08, rama `claude/impl-rediseno-a-20261208`)
Peldaño: `TESTED` en `packages/diseno_flutter` (unitarios y de widget; sin dispositivo, sin capturas, sin MP4).
Entorno: Flutter 3.44.8 instalado en la sesión; sin Docker, así que **no se regeneraron goldens** (falta regenerar goldens en Linux con `pasanaku-flutter-linux:3.44.8`; H8.S1.M4 es del hito par y no se tocó).
| ID | Resultado | Evidencia |
| H5.S2.M2 | A MEDIAS: `RodilloDeCifras`, 7 tests | `evidencia/h5-s2-m2-rodillo.txt` |
| H5.S2.M6 | A MEDIAS: `RefrescoDeMarca`, 7 tests | `evidencia/h5-s2-m6-refresco.txt` |
| H5.S3.M1 | A MEDIAS: capa propia en héroe y barra, 4 tests con mutante | `evidencia/h5-s3-m1-capas.txt` |
| H7.S2.M1 | A MEDIAS: `ChecklistDeActivacion`, 7 tests | `evidencia/h7-s2-m1-checklist.txt` |
| H7.S1.M2 | A MEDIAS: barrido de errores crudos vacío | `evidencia/h7-s1-m2-errores-crudos.txt` |
No cubierto: ninguna de las piezas nuevas está cableada a una pantalla (cambiar pantallas sin captura sería adivinar); sin MP4, capturas ni perfil. Quedan sin tocar en hitos impares: H5.S2.M3, M5, M8, M9, H5.S3.M2 y H7.S1.M1, H7.S2.M2–M4 (TODO); H5.S2.M8 depende de `CelebracionDeExito` (H4.S3.M6, hito par).
Falta solo la corrida en TEST/dispositivo (Mac de Pablo) para las cinco.

## Sesión impl4, hitos impares (2026-12-08, rama `claude/impl4-rediseno-impares-20261208`, base `origin/dev`)
Peldaño de evidencia (regla 30): **TESTED** en `packages/diseno_flutter` y `apps/movil` (suites completas en verde con la
fusión de `origin/dev`), con **prueba visual** hecha sobre goldens regenerados en Linux y mirados uno por uno. **No VERIFIED**:
nada se ejercitó contra un backend real ni en un teléfono (los datos de las pruebas de pantalla están doblados, regla 65).
Entorno: Flutter 3.44.8 (la versión del CI) en Linux x86_64, bajado de `storage.googleapis.com`; Docker se levantó pero la
imagen `pasanaku-flutter-linux:3.44.8` no existe en este contenedor, así que los goldens salen de esa misma versión de Flutter
en Linux amd64 y **no de la imagen del proyecto** (declarado en cada evidencia). El job «App — goldens (Linux)» sigue siendo el árbitro.

### Filas de hitos impares que cambiaron de estado en esta sesión
| ID | Antes | Ahora | Evidencia |
|---|---|---|---|
| H3.S1.M3 | A MEDIAS | **HECHO** (6 goldens: hoja, diálogo y aviso, claro y oscuro) | `evidencia/h3-s1-m3-superficies.txt` |
| H3.S1.M5 | A MEDIAS | **HECHO** (`FondoDeMarca.raiz` en Inicio, Grupos, Mi estado y Perfil; 66 goldens regenerados) | `evidencia/h3-s1-m5-halo-en-raiz.txt` |
| H5.S3.M2 | TODO | **HECHO** (revisión de movimiento: 4 hallazgos corregidos, 7 declarados) | `evidencia/movimiento/revision.md` |
| H7.S1.M2 | A MEDIAS | **HECHO** (auditoría de 69 códigos, 18 goldens de error, defecto de «Referencia:» vacía corregido) | `evidencia/h7-s1-m2-errores-crudos.txt` |
| H7.S2.M1 | A MEDIAS | **HECHO** (lista de activación en Inicio con datos reales, 18 goldens) | `evidencia/h7-s2-m1-activacion-en-inicio.txt` |
| H7.S2.M4 | TODO | **HECHO** (6 láminas de tienda como propuesta, en `test/goldens/imagenes/aso_*.png`) | `evidencia/h7-s2-m4-laminas-aso.txt` |
| H5.S2.M2 | A MEDIAS | A MEDIAS (el rodillo ya lo usa el héroe; falta MP4) | `evidencia/h5-s2-m2-rodillo-cableado.txt` |
| H5.S2.M3 | TODO | A MEDIAS (hero del nombre del grupo; falta MP4) | `evidencia/h5-s2-m3-heroe-del-grupo.txt` |
| H5.S2.M5 | TODO | A MEDIAS (hojas con resorte; falta MP4 y migrar 6 hojas) | `evidencia/h5-s2-m5-hoja-con-resorte.txt` |
| H5.S2.M6 | A MEDIAS | A MEDIAS (7 pantallas migradas; falta MP4 y 4 pantallas) | `evidencia/h5-s2-m6-refresco-migrado.txt` |
| H5.S2.M8 | TODO | A MEDIAS (tilde + confeti con cobro confirmado; falta MP4) | `evidencia/h5-s2-m8-exito-de-aporte.txt` |
| H5.S2.M9 | TODO | A MEDIAS (prueba automática de 10 s; faltan los MP4) | `evidencia/h5-s2-m9-nada-se-mueve-solo.txt` |
| H7.S1.M1 | TODO | A MEDIAS (barrido y propuestas; ninguna mejora de texto aplicada) | `evidencia/textos-antes-despues.md` |
| H7.S2.M2 | TODO | A MEDIAS (tarjeta de invitación; falta compartirla como imagen) | `evidencia/h7-s2-m2-tarjeta-de-invitacion.txt` |
| H7.S2.M3 | TODO | A MEDIAS (tarjeta «Mi turno llegó»; falta decidir si se comparte) | `evidencia/h7-s2-m3-mi-turno-llego.txt` |
| H9.S1.M1 | TODO | A MEDIAS (galería del lote publicada, privada; no es la final) | `evidencia/h9-s1-m1-galeria-impares.txt` |

Siguen como estaban, **solo por necesitar dispositivo o emulador** (MP4, perfil o capturas de teléfono): H3.S1.M4, H5.S2.M1, H5.S2.M4
y H5.S3.M1. Esas cuatro filas no se tocaron en esta sesión.

### Comandos de cierre (salida literal en cada archivo de evidencia)
```text
(packages/diseno_flutter) flutter test test/unidad test/widget test/a11y test/goldens --timeout 60s  -> 00:56 +452: All tests passed!
(apps/movil) flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion test/alianzas test/a11y test/goldens --timeout 60s  -> 04:46 +1840: All tests passed!
flutter analyze --fatal-infos (ambos) -> No issues found!   ·   dart format --output=none --set-exit-if-changed lib test (ambos) -> 0 cambios
python3 scripts/verificar_frontend.py diseno|movil -> TODO OK (se corrigió un archivo de 220 líneas partiéndolo en dos)
bash scripts/ci/sin_capturas.sh origin/dev -> OK (los PNG nuevos viven bajo goldens/)
python3 .claude/hooks/report_gate.py --self-test -> 14 PASS, 0 FAIL   ·   blocker_gate.py --self-test -> 11 PASS, 0 FAIL
```

### No cubierto
- Ningún MP4, perfil de rendimiento, háptico real ni captura de teléfono: no hay dispositivo.
- Nada se ejercitó contra backend real; los datos de pantalla (kyc, grupos, movimientos, cobro) están doblados y declarados.
- Los goldens no salen de la imagen `pasanaku-flutter-linux`; si el job de CI discrepa, ese manda.
- Las 6 hojas con `showModalBottomSheet` directo (identidad, conversaciones) y 4 pantallas con `RefreshIndicator` no se migraron.
- Los 13 mensajes de error sin pista de acción no se reescribieron (necesitan decisión de negocio o de voz).

### Desvíos del plan
- Los PNG de las láminas de tienda (H7.S2.M4) y de las capturas nuevas viven bajo `test/goldens/`, no en `evidencia/`: el guard `sin_capturas.sh` rechaza PNG nuevos fuera de ahí.
- Al fusionar `origin/dev` hubo conflictos con la sesión par en `celebracion_de_exito.dart`, `hoja_de_confirmacion.dart`, `estado_error_test.dart` y 38 goldens: se conservó lo de las dos partes (ver mensaje de la fusión) y los goldens se regeneraron.
- `pantalla_con_cabecera.dart` pasó de 220 a 72 líneas al mover su delegado a `pantalla_con_cabecera_delegado.dart` (gate de 200 líneas).

### Riesgos residuales y deuda
- Un cambio de `HojaDeConfirmacion` y de `mostrarHojaDeMarca` toca todas las hojas compartidas: la animación de entrada pasó al resorte de la casa.
- `EstadoError` (de la sesión par) titula «No pudimos cargarlo» incluso para un rechazo de regla (p. ej. saldo insuficiente): se ve en `h7_error_saldo_*`. Es de esa pieza, no se tocó.
- El código de `TourEnStages`, `TransicionConZoom` y `CelebracionStage` no tiene consumidor en `apps/movil/lib`.

### Decisiones y ambigüedades (a quién confirmárselas)
- «Primera recarga» (H7.S2.M1) = la billetera tiene algún movimiento: el contrato no distingue recarga de otra entrada. **A Pablo.**
- El producto se llama «Aporteo» en `app_real.dart` y en los textos de invitar y «AportaYa» en el resto de la app. **A Pablo, antes de publicar láminas o mensajes compartidos.**
- Los titulares de las láminas de tienda y las afirmaciones de custodia («separada del dinero de la empresa») hay que aprobarlos. **A Pablo y a cumplimiento.**
- Texto «Recibiste tu entrega» y «Te invito a mi pasanaku»: copy propio sin aprobar. **A Pablo.**
- Qué debe decir cada mensaje de error sin acción (AP-CU04-01, AP-CU13-01, AP-CU20-02, AP-CU21-04, AP-CU69-04). **A producto/negocio.**
- Si «Mi turno llegó» se comparte, y con o sin importe (`ocultarImporte` ya existe). **A Pablo.**

### Procesos
Se levantó `dockerd` en segundo plano para intentar los goldens con la imagen del proyecto; se detuvo al cerrar. No queda nada corriendo.


## Sesión impl4, hitos pares (2026-12-08, rama `claude/impl4-rediseno-pares-20261208`)

Peldaño: **TESTED** en `diseno_flutter` y `apps/movil` (pruebas dirigidas en verde); los goldens se generaron en
Linux con Flutter 3.44.8 y se miraron. No es `REGRESSION_VERIFIED`: no se corrió la suite completa de la app ni
la CI de la rama.

**Entorno.** No existía la imagen `pasanaku-flutter-linux:3.44.8`. Docker levantó (`dockerd`), pero se usó el SDK
3.44.8 de `storage.googleapis.com` instalado en este contenedor Linux (misma versión y SO que la CI). Antes de
regenerar nada, los 38 goldens de `diseno_flutter` y 305 de la app pasaron píxel a píxel sin cambios: la línea
base de este entorno coincide con la versionada. El cliente Dart de `notificaciones` estaba contaminado con
modelos de identidad en `lib/src` (salida ignorada por git); se regeneró con
`gradlew :servicios:notificaciones:generarClienteDart`.

**Cerradas (HECHO):** H4.S2.M5 (tarjeta de grupo, datos y peor caso), H4.S3.M3 (vacío y error × 2 temas),
H4.S3.M7 (teclado), H6.S4.M4 (bandeja, 3 viewports × 2 temas, datos y peor caso).
**Bug real hallado por la captura:** el chip de estado de `ItemPasanaku` desbordaba 153 px con un estado largo;
se corrigió con `Flexible`.

**Llamadores:** `EncabezadoDeSaldo` usa `decimalesDiscretos` (con `colorDeDecimales: heroTexto2`, porque `text2`
es oscuro sobre el verde); `AporteRegistrado` invoca `CelebracionDeExito(confeti: true)` solo con obligación
PAGADO y aporte nuevo (91.3); `HojaDeConfirmacion` se bloquea sola mientras `cargando`.

**Siguen A MEDIAS solo por el MP4 (no se puede grabar acá):** H4.S1.M3 (además el rodillo no tiene llamador: el
plan no dice dónde), H4.S1.M6, H4.S2.M3, H4.S3.M2, H4.S3.M5, H4.S3.M6.
**A MEDIAS por trabajo pendiente real, no tocado:** H4.S1.M9 (91 `Icons.`), H4.S2.M2, H4.S2.M6, H4.S2.M7,
H4.S3.M4, H6.S1.M1–M4, H6.S2.M1, H6.S2.M9 (sin líneas de desglose en el contrato), H6.S3.M1/M3/M4/M6,
H6.S4.M1/M5. TODO de pares sin empezar: H4.S3.M8, H6.S2.M3–M8/M10, H6.S3.M2/M5, H6.S4.M2/M3/M6, H8.S1.M4,
H8.S2.M2/M3, H8.S3.M1/M2.

**Evidencia:** `evidencia/h4-pares-goldens-linux.txt`, `h4-pares-decimales-billetera.txt`,
`h6-s2-m9-celebracion.txt`, `revision-sistema.md`. **No cubierto:** recorrido web/Playwright, dispositivo real,
suite completa de la app tras el merge con `dev`.


## Sesión dec2-a (2026-12-09) — videos de H3/H4, barrido de íconos y hallazgos
- Peldaño: `TESTED` en apps/movil; `VERIFIED` solo para las piezas de diseño con cuadros inspeccionados (reloj simulado, sin dispositivo).
- Detalle y comandos: [evidencia/h3-h4-videos-y-hallazgos.txt](./evidencia/h3-h4-videos-y-hallazgos.txt) y [evidencia/h4-s1-m9-barrido-iconos.txt](./evidencia/h4-s1-m9-barrido-iconos.txt). Los MP4 y capturas nuevas NO se versionan (gate de CI): se regeneran con `video_movimiento_test.dart` + `herramientas/cuadros_a_mp4.sh`.
- Corregidos por lo visto en los cuadros: tilde invisible de `CelebracionDeExito`, brillo invisible del esqueleto en oscuro, destello de fondo en `TransicionDeEje`.
- No cubierto: dispositivo real; íconos Material que aún dibujan componentes del paquete; desborde de 22 px del «Banner de pauta» (preexistente).

## Sesión impl-B, H5 en adelante (2026-12-09, rama `claude/dec2-rediseno-b-20261209`)
Peldaño de evidencia: **TESTED** en paquete y app, **prueba visual** con video (cuadros miradas) y capturas; **no VERIFIED** (sin teléfono real ni runtime contra backend).

### Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H5.S2.M1 | Video de la entrada de Inicio (app real) + 3 cuadros por tema | `videos_de_pantallas_test.dart` → `+7`; `evidencia/movimiento/videos-h5.md` | PASS |
| H5.S2.M2 | MP4 del rodillo de cifras (el cableado a Inicio es de la sesión impares) | `videos_de_piezas_test.dart` → `+20` | PASS |
| H5.S2.M4 | MP4 de la píldora de la barra, interrumpible (normal/reducido, 2 temas) | idem | PASS |
| H5.S2.M5 | MP4 de la hoja con gesto (física del modal de Material) | idem | PASS |
| H5.S2.M8 | MP4 del éxito de aporte; **bug corregido: tilde verde sobre verde** (`celebracion_de_exito_test` con mutante) | idem; diseno `+399` | PASS |
| H5.S2.M9 | 5 MP4 de 10 s: 0 de 300 cuadros distintos (Ayuda 1) | `evidencia/movimiento/diez-segundos.md` | PASS |

Salidas: `evidencia/h5-videos-y-tilde.txt`. Revisión complementaria de movimiento: `evidencia/movimiento/revision-impl-b.md`.

**Duplicado resuelto al fusionar:** impl-B había implementado una checklist de Inicio (`ChecklistDeInicio`, 2 pasos) y el arreglo del tour (H5.S3.M2) que la sesión impares ya había mergeado a `dev` (PR #801: `ActivacionDeInicio`, 3 pasos, y su revisión). Se **retiró la versión de impl-B** y se adoptó la de `dev`; H7.S2.M1 y H5.S3.M2 son de esa sesión.

### A medias
- **H5.S2.M6** — Anda: `RefrescoDeMarca` con su MP4 mirado. No anda: ninguna pantalla lo usa. Falta: migrar las 10 pantallas con `RefreshIndicator` (pasan a `CustomScrollView`) con captura. Quedó en esta rama, compila.
- **H5.S3.M1** — Anda: capas `RepaintBoundary` (sesión anterior). Falta el perfil de cuadros: en `flutter test` no hay rasterizador real; exige dispositivo.

### Pendiente (sin tocar en esta sesión)
H5.S2.M3 (en `dev` figura A MEDIAS, sin video); H6.S1.M1–M4, H6.S2.M1/M3/M4/M6/M7/M8/M9/M10, H6.S3.M1–M6, H6.S4.M1–M3/M5/M6; H7.S1.M1/M2, H7.S2.M2–M4; H8 (goldens uno por uno, peor caso, rúbrica final, recorrido web, backoffice); H9.S1.M1–M3. Sin bloqueo externo: faltó tiempo de sesión.

### No cubierto
Dispositivo real (háptico, cuadros, cámara); los MP4 **no están en git** (`.gitignore` y `sin_capturas.sh` los prohíben): quedan en el contenedor de la sesión, con huellas en `evidencia/movimiento/videos-h5-huellas.txt` y reproducibles con el comando de `videos-h5.md`. Perfil de rendimiento. H7.S1.M2 sin capturas de error.

### Decisiones y ambigüedades (a confirmar con Pablo)
1. Cuatro duraciones de `Movimiento` > 320 ms (`celebracionDeAlta`, `reintento`, `destelloDeCaptura`, `confetiDeAporte`): se asumió que no son «disparadas por la persona».
2. La hoja usa la física del modal de Material, no un resorte propio.

### Procesos
Ninguno corriendo al cerrar (verificar con `pgrep -f flutter`). `dart_test.yaml` de `apps/movil` restaurado.


---

## Sesión dec3-rediseno-a (2026-12-09) — cierre de las filas abiertas de H1 a H4

Peldaño de evidencia de estas tres filas: **TESTED** en paquete y app, con **prueba visual** (capturas y MP4 mirados, claro y oscuro,
360/412/600 dp según la pieza). **No VERIFIED**: no se recorrió contra backend en runtime ni en teléfono real (queda para la persona).

### Completado (en esta sesión)
| ID | Qué se logró | Evidencia | Resultado |
|---|---|---|---|
| H4.S2.M2 | Tarjeta héroe con grano (`TexturaDeRuido`) y brillo que sigue al dedo (`BrilloAlTocar`, apagado con reducir movimiento); A9: se retira `TarjetaSaldo` | `evidencia/h4-s2-m2-ruido-brillo-y-a9.txt` | PASS (paquete +484, app goldens +364) |
| H4.S2.M6 | Las 5 pantallas con `AppBar` que quedaban pasan a la cabecera grande; `git grep "AppBar(" apps/movil/lib` = 0 | `evidencia/h4-s2-m6-cabecera-en-el-alta.txt` | PASS (app identidad+goldens +587) |
| H4.S2.M7 | `Alerta`, `Panel`, `Pestanas`, `BarraDePasos`, `ChipsDeFiltro`, `TarjetaKPI`, `RielDeTurnos` re-estilizados | `evidencia/h4-s2-m7-moleculas.txt` | PASS (8 pruebas nuevas) |

### Riesgos residuales nuevos
- **Letra al 200 % en 360 × 800:** el contrato, la verificación de identidad y la pantalla «identidad requerida» (en error de red) ya desbordaban antes (378 px,
  3 excepciones, 198 px, reproducido con `git stash`). Con la cabecera grande el desborde del contrato pasa a 568 px y el de «requerida» en error a 388 px.
  «Requerida» con datos ahora se desplaza y no desborda (prueba nueva). El contrato necesita rediseñar su panel de aceptación: no se tocó (fuera de alcance, anotado).
- El contrato no compacta la cabecera (su desplazamiento tiene controlador propio).
- **A9 resuelta por supuesto del plan, sin Pablo:** se borró `TarjetaSaldo` (solo estaba en el catálogo y en un test); revertible desde git.
- El registro «después» del catálogo ya no lista el desborde de 22 px del «Banner de pauta»; no se investigó por qué.
- Los goldens de la app se regeneraron en Linux (88 PNG en `test/goldens/imagenes` y los que viven bajo `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia`).

### No cubierto
Dispositivo real (háptico, 120 Hz, atrás del sistema, teclado); lector de pantalla real en las pestañas nuevas; 412 y 600 dp de las moléculas sueltas (solo 360; las pantallas reales sí están en los 3 viewports).

## Sesión dec3-B, H5 en adelante (2026-12-09, rama `claude/dec3-rediseno-b-20261209`, base `origin/dev`)
Avance de esta sesión: **0 filas pasan a HECHO** (86 / 126 se mantiene); 5 filas de H6.S2 siguen `A MEDIAS` con más cosas andando. Ninguna cumple todavía su CA completa ni la comparación «antes → después».
Peldaño de evidencia por área (regla 30): app móvil **TESTED** + prueba visual de las pantallas tocadas (capturas en Linux, miradas); no VERIFIED (sin runtime contra backend).

### A medias (las cuatro respuestas)
| Fila | Qué anda | Qué no anda | Qué falta | Dónde quedó |
|---|---|---|---|---|
| H6.S2.M6 transparencia | Sello de la cadena como héroe, título corto, cifra de bloques, «Dónde falla»; 4 pruebas; 24 capturas íntegra/rota | Pozo y libro de movimientos | Lectura del mayor por grupo (el contrato CU-73 solo trae integridad y conteo) o decisión de negocio | `pantalla_transparencia.dart`, `textos.dart`; compila, pruebas verdes |
| H6.S2.M8 retiro | Hoja de confirmación antes de enviar, resultado con `EstadoDeTramite`, sin el valor crudo del servidor; 3 pruebas | Comparación lado a lado de la permuta; la permuta no se re-capturó | Capturas del traspaso y la comparación | `pantalla_retiro.dart`, `textos_de_tramites_del_grupo.dart` |
| H6.S2.M7 turno | Rueda de 200 dp protagonista; 4 pruebas; 6 capturas | Revelado animado del sorteo | Animación con reducir movimiento y su prueba | `pantalla_turno.dart` |
| H6.S2.M3 grupos/nuevo | Vista previa de la tarjeta del grupo; 1 prueba nueva, 2 ajustadas (mismo valor, el nombre ahora está también en la tarjeta) | Asistente por pasos y monto grande | Partir el formulario (rompe ~20 pruebas) | `organismos_crear_grupo.dart`, `textos_de_conversion.dart` |
| H6.S2.M10 escáner | Marco animado sin bucle y quieto con reducir movimiento (3 pruebas), vista previa de unirse | Marco sobre cámara real | Teléfono real; comparación con el «antes» | `test/pasanaku/marco_de_escaneo_test.dart` |

### Evidencia
`evidencia/h6-b-sello-y-retiro.txt` (comandos y salidas literales). Cierre: `dart analyze --fatal-infos` limpio · `flutter test test/pasanaku test/widget test/unidad test/goldens test/a11y test/navegacion` → `+1543: All tests passed!` (exit 0) · `verificar_frontend.py movil` → «TODO OK» · `verificar_criterios.py` → «Sin divergencias» · `./gradlew testBarrido` → exit 0 (con Postgres 16 en 5433 y `aplicar.sql`) · `generateOpenApiClients` sin diff en git.

### No cubierto
Filas H5.S2.M3/M6, H5.S3.M1, H6.S1.M1–M4, H6.S2.M1/M4/M9, H6.S3.*, H6.S4.M1/M2/M3/M5/M6/M8, H7.S1.M1, H7.S2.M2/M3, H8.S1.M4, H8.S2.M2/M3, H8.S3.*, H9.S1.M1/M3: no se trabajaron en esta sesión (siguen como estaban). Los PNG viven en `evidencia/despues-b/` y no se versionan (`sin_capturas.sh`). No hay «antes» regenerado para comparar. Perfil de rendimiento y teléfono real: no hay en el contenedor.

### Hallazgos
1. Corregido: el resultado del retiro mostraba «Tu posición es DEUDORA» (valor crudo del servidor, regla 95.2.3).
2. Ambigüedad (confirmar con Pablo/Cumplimiento): `cadenaRota` dice «Es un hallazgo, se escaló»; la pantalla no sabe si se escaló algo.
3. Ambigüedad: la instrucción del visor de QR dice «el organizador» frente a D25.
4. Fuera de alcance, anotado: a 360 dp el riel de turnos se corta en el 7 (desplazamiento horizontal).
5. Entorno: Flutter no estaba instalado; se instaló 3.44.8 en `/opt/flutter` y se regeneraron clientes y tokens (nada de eso se versiona).
Procesos: Postgres de la sesión (contenedor `pg`) bajado; sin procesos en background.


## Sesión dec3-rediseno-c (2026-12-09, rama `claude/dec3-rediseno-c-20261209`, base `origin/dev`)

Filas tomadas: H6.S3.M1/M3/M4/M6, H6.S4.M1/M5, H7.S1.M1, H7.S2.M2/M3, H9.S1.M1/M3.

**HECHO (7, con H9.S1.M3):** H6.S3.M1 portada con vista previa de la billetera · H6.S3.M6 bienvenida con checklist · H6.S4.M1 perfil con escalera de nivel KYC · H6.S4.M5 ayuda con temas en tarjetas · H7.S2.M2 tarjeta de invitación como imagen con resumen · H7.S2.M3 «Mi turno llegó» compartible con importe oculto por defecto. Evidencia por fila en `evidencia/h6-*`, `evidencia/h7-*`.

**A MEDIAS (5), cada una con su motivo en el PLAN:**
- H6.S3.M3: celdas OTP hechas; biometría en `/ingreso` es `DECISION_REQUIRED` (guardar una credencial protegida por biometría; la sesión hoy no persiste credenciales).
- H6.S3.M4: línea de contexto por paso y auditoría de fricción; quitar o fusionar campos es decisión de negocio/Cumplimiento.
- H7.S1.M1: una mejora aplicada («a jugar» → «Entendido»); AP-CU13-01, AP-CU21-04, AP-CU69-04 exigen decisión de negocio; AP-CU20-02 se retira con D25.
- H9.S1.M1: galería privada de esta sesión publicada (ver PLAN); no es la galería final ni se miró en teléfono real.
- H9.S1.M3: ver PLAN (PR).

**Verificación:** Flutter 3.44.8 en Linux. `apps/movil` `flutter test` completo: 2200 pruebas; en la corrida completa falló una sola (`h8_centro_ayuda_oscuro`, golden esperado por el cambio, regenerado y mirado) y `etapa_y_refirma_del_grupo_test` apareció en rojo una vez y pasó 8/8 al correrlo solo (intermitente, no investigado: sin tocar). `flutter analyze` sin hallazgos en `apps/movil` y `packages/diseno_flutter`. `testBarrido` y `spotlessApply` BUILD SUCCESSFUL; `verificar_criterios.py` sin divergencias; generadores (`generar_ddl`, `catalogo_de_datos --escribir`, `inyectar_metadata`, `matriz_de_pruebas`) sin diff.

**No cubierto / riesgos:** nada se probó en teléfono real ni contra TEST; el nivel KYC y el resumen del grupo se probaron con dobles de proveedor (no contra identidad/grupos reales); la hoja de compartir del sistema y WhatsApp son un doble declarado. `packages/diseno_flutter`: 58 pruebas de catálogo (`catalogo_capturas_test` y afines) fallan igual antes y después de estos cambios (conjunto idéntico, ENVIRONMENT/preexistente, no clasificado a fondo). Se conserva `selector_de_tema.dart` sin uso en pantalla porque otro test (`selector_de_tema_con_teclado_test`) lo cubre; su dueño decide retirarlo con su prueba.
