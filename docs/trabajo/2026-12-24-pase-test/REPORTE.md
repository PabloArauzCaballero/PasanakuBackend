# Reporte — Ensayo del pase de `dev` a `test`

> **AVANCE: 21 / 21 — 100 %.** (microtareas del plan; el pase en sí no se ejecutó)

- Fecha: 2026-12-24 · Plan: [PLAN.md](./PLAN.md) · Guía: [GUIA-PASE.md](./GUIA-PASE.md) · Rama: `claude/n4-pase-test-20261224`
- Commit ensayado: **`981f64174`** = `dev` `2346ff724` + `test` `5b391ffd8` + N1 (#990) + N2 (#981). Los commits posteriores solo tocan `docs/`.
- Peldaño: `VERIFIED` en Docker local. **Nada se comprobó contra el servidor, Coolify ni el host real.**

## ¿Se puede subir?

**Sí, el commit `981f64174`, con condiciones.** No hacerlo como un push normal a `test`.

Condiciones: cargar `URL_BACKOFFICE`; comprobar los datos de `politica_mora`; respaldo restaurado y probado; entrada cerrada durante la construcción; CI de GitHub en verde; decidir qué se hace con #989. Detalle en la guía.

A favor: el esquema pasa en dos saltos sin perder filas, el CI local y las 22 imágenes están en verde, el stack queda sano y las operaciones que hoy fallan vuelven a funcionar. TEST hoy, si los datos del encargo son ciertos, está peor que después del pase.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1 | Compatibilidad de `63f1ed691` con el esquema de `5b391ffd8`: **no es compatible** | `integrationTest` + stack por Kong | `evidencia/h1-*` |
| H2 | `63f` → `5b` → `dev` con datos sintéticos, segunda pasada sin cambios | `despliegue/aplicar-esquema.sh` | `evidencia/h2-*` |
| H3 | Comparación de variables | `evidencia/h3-comparar-variables.py` | `evidencia/h3-variables.txt` |
| H4 | Rama con `dev` y `test`; #961 y #940 absorbidos; CI local en verde | secuencia de `ci.yml` | `evidencia/h4-*` |
| H5 | 22 imágenes y stack sano; ingreso y consultas por el gateway | `docker build`, `h5.py` | `evidencia/h5-stack.txt` |
| H6 | Guía, reporte y PR en borrador; vuelta atrás ensayada | — | `evidencia/h6-vuelta-atras.txt` |

## Compatibilidad de hoy (H1): riesgos concretos

Líneas de `63f1ed691`. Reproducidos en vivo (los 17 servicios figuran sanos mientras fallan).

| Operación | Respuesta | Causa | Dónde |
|---|---|---|---|
| Iniciar un grupo (CU-69) | 500 | inserta `grupos.periodo.monto_recaudado`, columna borrada | `servicios/grupos/.../CalendarioDelGrupoRepositorio.java:49`, llamado en `CU69IniciarGrupo.java:198` |
| Activar TOTP | 500 (SQLSTATE 42501) | la política de `factor_mfa` ya no deja escribir al titular | `servicios/identidad/.../FactorTotpRepositorio.java:86`, desde `EnrolarTotp.java:81` |
| Emitir invitación | 500 (42501) | igual, sobre `token_verificacion` | `servicios/identidad/.../EmitirTokenDeInvitacion.java:104` |

- Pruebas de `63f` sobre su esquema: 4 214 bien, 28 en rojo (CU-28 y CU-21 pago automático; ya fallaban sin cambiar nada).
- Sobre el esquema de `5b`: 848 fallos nuevos, casi todos porque las fixtures insertan la columna borrada. Con la columna repuesta quedan 38: los dos de RLS de arriba; 7 por datos de prueba con recargo sobre el 3 %; 28 de `cumplimiento`, de los cuales los revisados fallan al borrar filas ahora inmutables en la limpieza; 1 de semillas (cuenta `9.1.03`). No revisé uno por uno los 28.
- Contra el esquema de `dev` (ventana del pase): lo mismo, más 1 prueba de aislamiento de esquemas que no diagnostiqué.

## Ensayo de esquema (H2): cambios destructivos o sin reversa

| Cambio | Efecto | Reversa |
|---|---|---|
| `DROP COLUMN grupos.periodo.monto_recaudado` | se pierden los valores (2 de 9 filas tenían) | solo restaurando |
| `webhook_pasarela` pasa a particionada | filas copiadas (5/5); queda `webhook_pasarela_previa`; se quita la FK de `historial_estado_webhook` | solo restaurando |
| `CHECK` de `politica_mora` estrechado y tope de 3 % | con una fila `DIARIO_COMPUESTO` el trabajo falla **sin cambiar nada** | — |
| Triggers y `REVOKE` de solo inserción y estados sellados | el código viejo ya no puede escribir ni borrar ahí | solo restaurando |
| Políticas de fila por operación | causa de los dos 500 de RLS | solo restaurando |

Ninguna tabla ni fila desaparece; el mayor queda en 17 000 = 17 000; la deriva contra una base limpia es solo `webhook_pasarela_previa`.

## Variables (H3)
Única obligatoria nueva sin omisión: **`URL_BACKOFFICE`** (tumba `identidad`). Tabla completa en la guía y en `evidencia/h3-variables.txt`.

## `test` contra `dev` (H4)
`test` tiene 45 commits que `dev` no tiene por sha, con **cero diferencias de contenido** respecto de la base común (`git diff 88a1bd3dd origin/test` vacío). No hubo conflictos. #961 y #940: `git merge-tree(dev, PR)` da el mismo árbol que `dev`, o sea absorbidos.

CI local: `integrationTest` 4 468, `test` 1 807, `webTest` 2 059, contratos 135, sagas 8, barrido 54, sin fallos; cobertura, `spotlessCheck` y `verificar_criterios` en verde.

## Encontrado roto (no se tocó código de producto)
1. Los tres fallos de H1 (se corrigen con el pase).
2. En `dev` `9954e7ac8`, abrir un desafío de retiro respondía 500 por RLS; #982 lo corrigió y en `981f64174` responde 201.
3. El guion de N2 afirma que «el esquema solo expande, así que el código viejo sigue funcionando»: falso para este pase (`despliegue/host/reconstruir-si-cambio.sh`, comentario antes de `respaldar`).
4. `despliegue/TEST.md` dice que el segundo factor de TEST es `000000`; el guion de cuentas de servicio y `DesafioPorTipo.java` dicen que ese código ya no existe.
5. `lib.sh` del ensayo de arranque no genera todas las variables obligatorias de hoy ni el TOTP de `entregas`.

## A medias
Ninguna.

## Pendiente
| Qué | Qué lo destraba |
|---|---|
| Ejecutar el pase | una persona con acceso, siguiendo la guía |

## Evidencia
`evidencia/`: `h1-*` compatibilidad, `h2-*` esquema, `h3-*` variables, `h4-*` integración y CI, `h5-stack.txt`, `h6-vuelta-atras.txt`.

## No cubierto
- Servidor, Coolify, Traefik, certificados, PgBouncer y datos reales de TEST; el estado de TEST es el que dice el encargo.
- Guiones del host fuera del repo, incluido el que falló con el bloqueo de Gradle. El guion nuevo de N2 y el vigía no los ejecuté.
- Lo que entró a `dev` después de `2346ff724` (ya incluye #975, marketplace).
- #989 y las operaciones que declara rotas.
- Recorridos en navegador o teléfono: los fronts se comprobaron por HTTP, sin capturas.
- Ingreso de un operador humano al backoffice (solo el de una cuenta de servicio con TOTP).
- Completar el desafío de retiro (se abrió; no se verificó el código), retiros, cobros y webhooks en vivo.
- Vuelta atrás con PgBouncer y servicios conectados.

## Desvíos del plan
- Las imágenes se construyeron con copias de los `Dockerfile` (fuera del repo) que añaden CA y proxy. Yarn se bajó de `registry.npmjs.org` porque `repo.yarnpkg.com` está bloqueado.
- **`movil-web`**: la etapa de compilación usó `ubuntu:24.04` porque `deb.debian.org` está bloqueado; el repo usa `debian:trixie-slim`. En la última pasada la imagen salió de caché (`apps/movil` no cambió).
- MinIO de `mirror.gcr.io/bitnamilegacy` (no hay acceso a `quay.io`).
- Se añadió la medición contra el esquema de `dev`, la vuelta atrás y la repetición tras `dev`, N1 y N2.
- Al bajar el PostgreSQL de compilación antes de tiempo falló una imagen de `transparencia`; se repitió.

## Riesgos residuales
- Ventana de servicio roto durante la construcción; dura lo que tarden 17 imágenes en el host (no lo medí ahí).
- El respaldo del guion no frena el despliegue si falla.
- `webhook_pasarela_previa` conserva los avisos en crudo y su retención no está definida.

## Decisiones y ambigüedades
- Se incluyeron N1 y N2 al quedar sus PR en verde. Confirmar: Pablo.
- **#1001** (abierto por fuera de este trabajo) promueve a `test` exactamente `981f64174`. El PR de este ensayo es documentación y queda en borrador: no fusionar los dos.
