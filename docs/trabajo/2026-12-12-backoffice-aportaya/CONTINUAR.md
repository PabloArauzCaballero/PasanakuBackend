# Continuar: arreglo del backoffice de AportaYa (12/12/2026)

Punto de partida para retomar el trabajo justo donde quedó. Todo lo de abajo ya está en GitHub.

## 1. De dónde viene

El dueño mandó 5 capturas del backoffice desplegado con estos problemas:

- Guías «Cómo funciona» feas y repetidas.
- Sistemas vacío o sin poder crear datos.
- Mapa de flujos ilegible.
- Alta de usuario interno sin QR del autenticador.
- Triple factor para el super admin.
- Cuentas de servicio rotas.
- Tarifario y Parámetros que no se pueden editar.
- Mensajería toda en «no disponible».
- Visuales desordenados.

- Catálogo de fallas con causas y evidencia `archivo:línea`: [CATALOGO.md](CATALOGO.md). Al final tiene la tabla de las **20 decisiones**; el dueño eligió en todas la opción recomendada.
- Avance por tarea (30 filas, misma fuente que el tablero): [tareas.json](tareas.json).
- Reglas que lleva el prompt de cada carril: [reglas-comunes-de-carril.md](reglas-comunes-de-carril.md).
- Tablero de avance, privado de la cuenta: https://claude.ai/artifact/RWKyb5mfquuteUYNDMsyEn

Al cierre (12/12/2026, 20:15 UTC): **27/30 tareas hechas (90 %)**, contando un PR abierto en revisión como hecho. **Terminaron los 14 carriles y no queda ninguna sesión trabajando.** Los 14 PR están abiertos, listos para revisión y sin fusionar; ninguno es borrador.

Faltan 3 tareas, y ninguna se puede hacer antes de fusionar:

| Fila | Tarea | Qué la destraba |
|---|---|---|
| 4 | Paso de seguridad en dos pasos: PR + prueba en TEST | Que una persona abra el PR propio (§3.1) |
| 28 | Triple factor del SUPER_ADMIN | Que se fusione #946 (L2) |
| 30 | Migración visual por módulo | Que se fusionen L9 a L14 |

## 2. Estado de cada carril (PR hacia `dev`)

| Carril | Tema | Rama | PR | Estado al cierre |
|---|---|---|---|---|
| propio | Paso de seguridad en dos pasos (desafío al abrir, código por correo) | `wip/claude/stepup-dos-pasos-20261212` | **sin PR** | Hay que abrirlo a mano (ver §3) |
| L1 | Paso de seguridad en dinero y recuperaciones | `claude/l1-stepup-dinero-recuperaciones-20261212` | #942 | Listo. **Apunta a la rama wip**, no a `dev` |
| L2 | QR del autenticador obligatorio al ingresar | `claude/l2-totp-qr-al-ingresar-20261212` | #946 | Listo. Probado contra Prism y dobles, no contra identidad real |
| L3 | Cuentas de servicio (candidatas, selector, seed) | `claude/l3-cuentas-de-servicio-20261212` | #944 | Listo |
| L4 | Gmail, `URL_BACKOFFICE` que falla cerrado, Prometheus y OTel | `claude/l4-config-despliegue-20261212` | #947 | Listo. Decisiones A1 y A2 a confirmar por Pablo |
| L5 | Visuales rotos, botón primario verde de marca | `claude/l5-visuales-rotos-20261212` | #941 | Listo |
| L6 | Despliegues, respaldos e incidentes (`/plataforma` en auditoria) | `claude/l6-despliegues-respaldos-incidentes-20261212` | #948 | Listo |
| L7 | Servicios y SLO: 17 servicios, ficha, estado combinado | `claude/l7-servicios-slo-ficha-20261212` | #945 | Listo. Depende de L6 y de un paso en `ci.yml` |
| L8 | Generador sin servicio «src», 15 flujos, mapa en grafo | `claude/l8-mapa-de-flujos-grafo-20261212` | #943 | Listo. Faltan las capturas en el PR |
| L9 | Tarifario «Nueva versión» | `claude/l9-tarifario-nueva-version-20261212` | #950 | Listo. Contrato de tarifas en 5.2.0 (commit e94d87c2). Si #949 entra primero, el choque es sólo de texto en `info.version` y en el changelog: se conservan las dos entradas y queda 5.2.0 |
| L10 | Parámetros: cuatro ojos con UX clara | `claude/l10-parametros-cuatro-ojos-20261212` | #949 | Listo. El backend real es `servicios/tarifas`: contrato 5.1.0 con `POST /tarifas/parametros/versiones/{id}/rechazo`. Con #950 sólo choca el texto de la versión (ver L9) |
| L11 | Mensajería: estados reales, plantillas con aprobación, alta de proveedor | `claude/l11-mensajeria-plantillas-20261212` | #954 | Listo. **Sale de la rama de L4**: fusionar #947 primero; sin #947, su CI falla en `verificar_seguridad` |
| L12 | Catálogos operativos persistidos en base | `claude/l12-catalogos-persistentes-20261212` | #951 | Listo. Probado en vivo con PostgreSQL. Antes de desplegar hay que aplicar el esquema y las semillas |
| L13 | Reportes: GRANT por columna, consultas reparadas, error con ID | `claude/l13-reportes-permisos-20261212` | #953 | Listo |
| L14 | Guía de procedimientos única con enlace «Ver procedimiento» | `claude/l14-guia-procedimientos-20261212` | #952 | Listo. Guía en `/ayuda/procedimientos` y «Ver procedimiento» desde `layout/nota-de-la-vista.ts` |

Sesiones en la nube, con padre `session_017i5ct8UmBnwu4V5oVd1HL8`:

| Carril | Sesión |
|---|---|
| L1 | session_017i5ctAi1TfBMN322VFBZXk |
| L2 | session_017i5ct9N2A6CbYqrXUxFyv1 |
| L3 | session_017i5ctAd72sFKaGKY1e81ue |
| L4 | session_017i5ctAyjGq9qWDw2MPvWTU |
| L5 | session_017i5ctB58i3kLgtac6353v8 |
| L6 | session_017i5ctBCu2qVoYQQnEGhsZq |
| L7 | session_017i5ct7LbHM6YAvm6eorLqW |
| L8 | session_017i5ct99V6GYbkVVBhyux23 |
| L9 | session_017i5ct73AmtbdEMhBhqcqqg |
| L10 | session_017i5ct9SUoCnuHqHTpZR79K |
| L11 | session_017i5ct96TXPvAtKZ8yDi65t |
| L12 | session_017i5ct8UtctvczEHs1Rq7z8 |
| L13 | session_017i5ct8p7WjwFkLAJHzVYk7 |
| L14 | session_017i5ct9uMZEaYR4nuWvhbjz |

Cada sesión manda un resumen a la padre al terminar. Si la padre ya no existe, mirá el PR del carril: la descripción y `docs/trabajo/2026-12-12-<carril>/REPORTE.md` tienen lo mismo.

## 3. Qué hacer ahora, en orden

1. **Abrir el PR propio**, desde `wip/claude/stepup-dos-pasos-20261212` hacia `dev`: https://github.com/PabloArauzCaballero/PasanakuBackend/pull/new/wip/claude/stepup-dos-pasos-20261212
   - La sesión original no pudo abrirlo porque un hook la bloqueaba.
   - Si las reglas del repo no aceptan PR desde `wip/*`, creá la rama `claude/stepup-dos-pasos-20261212` en el mismo commit y abrí el PR desde ella.
   - Detalle del cambio: `docs/trabajo/2026-12-12-stepup-dos-pasos/PLAN.md` y `REPORTE.md`.
2. **Orden de fusión del paso de seguridad.** Primero el PR propio (§3.1). Después se reorienta #942 (L1) a `dev`, se trae `dev` y se fusiona.
3. **Revisar y fusionar los 14 PR en `dev`.** Pares que van en este orden:

   | Primero | Después | Motivo |
   |---|---|---|
   | PR propio | #942 (L1) | #942 apunta a la rama wip; hay que reorientarlo a `dev` |
   | #947 (L4) | #954 (L11) | #954 sale de la rama de L4, que trae el adaptador de Gmail |
   | #948 (L6) | #945 (L7) | La ficha de L7 usa la tabla de despliegues de L6 |
   | #949 (L10) | #950 (L9) | Cualquier orden sirve; si #949 entra primero, se conservan las dos entradas del changelog y queda 5.2.0 |

   El resto (#941, #943, #944, #946, #951, #952, #953) no depende de otro PR.
   - Archivos generados que pueden dar conflicto: `catalogo-operaciones.json`, `operaciones.json`, `sql/**`, postman y clientes. **Se regeneran**, no se resuelven a mano.
   - Después de cada fusión, actualizá en `tareas.json` la fila del carril (de «en revisión» a «fusionado»).
4. **Lanzar lo que falta** (filas 28 y 30 de `tareas.json`) con las mismas reglas comunes y archivos disjuntos:
   - **Triple factor del SUPER_ADMIN** (contraseña + código por correo + autenticador verificado). Se lanza cuando se fusione L2 (#946), porque se construye sobre su QR.
   - **Migración visual por módulo** con primitivas compartidas. Se lanza cuando se fusionen L9 a L14, porque toca sus mismas pantallas. Conviene un carril por módulo.
5. **Prueba en TEST** del paso de seguridad en dos pasos (fila 4): crear un usuario interno y firmar un acto con código por correo y con TOTP.

## 4. Antes de promover a producción (configuración en Coolify)

Ningún secreto va en el repo ni en el chat. Se cargan en Coolify.

- `URL_BACKOFFICE`: sin esta variable, identidad no arranca (L4 lo hace fallar cerrado).
- `NOTIFICATION_EMAIL_PROVIDER=gmail_api`, `GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET`, `GMAIL_REFRESH_TOKEN` y `GMAIL_FROM_EMAIL`.
- `APORTAYA_OPERACION_SECRETO_DE_REGISTRO`: es el secreto HMAC del receptor de despliegues de L6. Va en Coolify y en el compose.

## 5. Decisiones abiertas de personas

- **L4:** A1 y A2 (ver el PR #947), a confirmar por Pablo.
- **L13:**
  - Seguridad: excepción a la regla 98.1.1 por los GRANT de lectura entre esquemas.
  - Negocio: significado de las columnas que reemplazaron a las inexistentes.
- **L2:** la ruta de Kong `identidad--sesion` no tiene límite de intentos, y la rotación del TOTP no cuenta intentos fallidos. Kong es de otro carril: hace falta uno nuevo.
- **L10:** confirmar con Pablo quién rechaza, si «Aplicada» se deriva del estado y el largo del motivo (10 a 500).
- **L12:** confirmar con Pablo y Cumplimiento qué significa la baja lógica, de dónde salen las bases normativas sembradas y los códigos de error bajo CU-130.
- **L11:** confirmar con Pablo:
  - A1: el permiso ADMIN_PLATAFORMA para escribir.
  - A2: la plantilla nueva queda inactiva hasta que se aprueba.
  - A3: el proveedor nuevo queda inactivo con salud 100.
- **L9 (Pablo y Finanzas):** al clonar una versión del tarifario no se copia `concepto_tarifa`, así que la versión nueva sale sin precios. Decidir si se copian.
- **L7:** paso de verificación del catálogo en `ci.yml`. El comando está en el PR #945.

## 6. Lo que no está probado

| Carril | Qué falta probar |
|---|---|
| L7 y L13 | De punta a punta contra el servicio real: los entornos no tienen Docker. Las pruebas de L7 usan backend simulado; L13 corrió con un Postgres local. |
| L13 | Sus integrationTest con Testcontainers, por la misma falta de Docker. |
| L2 | El front se probó contra Prism y dobles, no contra el servicio de identidad real. |
| L9 | El recorrido de punta a punta usó identidad como doble (JWKS). Las 15 capturas quedaron en la sesión, sin adjuntar al PR. |
| L10 | De punta a punta con tarifas real detrás del gateway. |
| L11 | La prueba visual se hizo contra dobles de la API y las capturas no se publicaron. |
| L12 | El CI del PR y la regresión E2E completa del backoffice. |
| L5 | En la captura oscura, el botón «Crear usuario» parecía no tener texto. L5 no pudo reproducirlo en `dev`. Revisarlo en TEST. |
| — | `nucleo/entrada-estricta.spec.ts` ya fallaba en `dev` (9/9) antes de este trabajo. No se tocó. |

## 7. Pendientes chicos

- **L14:**
  - `rutas/cumplimiento/verificaciones/vista-como-funciona.ts` todavía arma su guía a mano.
  - `packages/tutoriales` todavía no enlaza a la guía.

- Borrar `obtenerEvidenciaAtada`, que quedó sin uso en `paso-de-seguridad-v2.ts`.
- Adjuntar las capturas a los PR #943 (L8), #950 (L9), #952 (L14) y #954 (L11).
- L8 tocó un archivo fuera de su carril: `servicios/auditoria/.../catalogo-operaciones.json`.

## 8. Cómo levantar el entorno local

```bash
./gradlew generateOpenApiClients --no-parallel --no-build-cache
node packages/tokens/scripts/a-css.mjs
```

Después: `typecheck`, `ng test` y Playwright (`apps/backoffice/e2e`) del backoffice, y `python scripts/verificar_frontend.py backoffice` para el límite de 200 líneas.
