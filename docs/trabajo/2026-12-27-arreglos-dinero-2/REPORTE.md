# Reporte — arreglos de dinero 2 (PR #1214), sobre la séptima aprobada

> **AVANCE: 6 / 9 — 66,7 %.**

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-arreglos-dinero-2-20261227`
- Peldaño del trabajo (regla 30): `TESTED`, sin rojos conocidos. La integración completa y los e2e quedan para la CI de la unión.

## Completado

| ID | Qué se logró | Comando | Resultado |
| --- | --- | --- | --- |
| H1.S1.M1 | Unida la séptima aprobada (`ed537ea0e`) sin choques; identidad **3.0.0**, nucleo-financiero **4.0.0** (incompatibles) | `git merge ed537ea0e` | `937b4a4ad` |
| H1.S1.M2 | Servidor sin contenedor | `gradlew … testClasses test webTest testBarrido spotlessCheck` | en verde (repetido en identidad y nucleo-financiero tras la revisión) |
| H1.S1.M3 | Gates y generados | `scripts/verificar_*.py`, `bash scripts/regenerar.sh` | `verificar=18 rojos=0`; `Todo al dia: no cambio ningun archivo generado.` |
| H1.S1.M4 | `desdeCuando` con su prueba | `ng test --include=src/fecha/fecha.spec.ts` | `Tests 33 passed` (antes de unir `ed537ea0e`, que no toca web) |
| H1.S1.M5 | Cada arreglo del servidor, quitado, pone su prueba en rojo | `integrationTest` | 6 de 6 (antes de unir `ed537ea0e`, que no toca esos archivos) |
| H1.S1.M9 | Mutaciones de web y app sobre la unión, y accesibilidad del backoffice | ver Evidencia | 15 de 15 en rojo; a11y `58 archivos, 130 pruebas` en verde |

Al repetir las mutaciones, cinco no ponían nada en rojo (cambio de cuenta en el portal, «a partir del» del backoffice y
`AP-CU21-15`/`18`/`19` en la app). Se agregaron sus pruebas (`53ba9eaff`) y ahora las cinco dan rojo al quitar el arreglo.
El doble de la cuota pasó a `doble_de_cuota.dart` por el límite de 200 líneas.

## Arreglos pedidos por la revisión

- `EstadoGrupoPorGrupo`: marca por pedido; tras el primer fallo no sale otra consulta. `primerFallo` exige como máximo 8 y pasó 5 de 5
  corridas seguidas (antes fallaba con `40 to be less than: 30`).
- `CU149CuentaDelNegocioDeSocio`: `turnarse` antes de mirar la clave, con `dosALaVez`. `CU149CambioDeCuentaConfirmadoTest` 4/4,
  `…CuentaDelNegocio*` 17/17.
  La prueba de carrera **también pasa con el orden anterior**: la clave ya se turnaba por (persona, operación, clave). El cambio
  queda como resguardo; no hay un fallo reproducido.
- App: «No recibimos respuesta» en vez de «Se cortó la conexión».
- Generados: catálogos de operaciones y servicios; `verificar=18 rojos=0`.

## A medias

### H1.S1.M6 — integración y contratos

- **Qué anda:** sobre la unión, `contractTest` de identidad 26/26 (con `RECORRIDO=1`). Antes de unir `ed537ea0e`, con PostgreSQL local:
  identidad 759 de 802 y nucleo-financiero 1.000 de 1.364 en verde; el resto pedía contenedor, salvo dos que pasan con `TZ=UTC`.
- **Qué no anda:** las clases que piden contenedor no quedaron verificadas. `pesado-db.sh` corre una clase (4/4), pero con el módulo entero
  la herramienta falla: el PostgreSQL local admite 100 conexiones y el contenedor de pruebas 200 (`too many clients already`).
- **Qué falta:** la CI con Docker sobre la unión.
- **Dónde quedó:** nada a medias en el código.

### H1.S1.M7 — app

- **Qué anda:** generados los `.g.dart` (`959 de 959`), `dart analyze` sin avisos; las carpetas de cuota, billetera, cuenta suspendida,
  accesibilidad de flujos críticos y retiro: 705 en verde.
- **Qué no anda:** 2 comparaciones de imagen de `tarjeta_compartible_test.dart` fallan en Mac (no cuentan).
- **Qué falta:** la suite completa, en la CI.
- **Dónde quedó:** subido.

**Captura de la cuota:** cambia `PantallaAportar` solo en los estados nuevos «No sabemos si tu pago salió» y «Tu pago no salió»
(`FalloDelAporte`). Ninguna referencia de `test/goldens` dibuja esa pantalla, así que ninguna imagen de Linux queda vieja.

## Pendiente

| ID | Estado | Qué lo destraba |
| --- | --- | --- |
| H1.S1.M8 | TODO | e2e de `portal-socios` (`e2e/portal.e2e.ts`, `e2e-test/retiro-con-segundo-factor.e2e.ts`): la CI |

## Evidencia

Servidor (antes de unir `ed537ea0e`), arreglo quitado → rojo: candado `1/1`, lado `27,1`, sesión `6,2`, desde `9,1`, cuenta `3,2`,
ligadura `9,1`.

Unión:

```text
identidad   test 375 · webTest 287 · testBarrido 4        0 fallos
nucleo      test · webTest · testBarrido · spotlessCheck      BUILD SUCCESSFUL (tras la revisión)
comun-web   test 146 · comun-dominio test 252             0 fallos
portal      typecheck 0 · Tests 198 passed
backoffice  typecheck 0 · All files pass linting · a11y 130 passed
mutaciones  portal 5/5 · backoffice 2/2 · app 8/8 en rojo
```

## Anotado como pendiente (no se tocó)

- `EnvioDelCodigoDeIngreso.java:72-77`: el candado de la persona queda tomado mientras se manda el correo.
- `docs/operacion/frenos-repetidos.sql` necesita el visto del dueño antes de usarse.

## No cubierto

- Kafka, e2e, imágenes, integración completa y `contractTest` de nucleo-financiero sobre la unión.
- La suite completa de specs del backoffice (2.706 en verde) es de antes de unir `ed537ea0e`, que no toca web.

## Desvíos del plan

- Las pruebas con base corrieron contra el PostgreSQL local, no contra Testcontainers.

## Riesgos residuales

- `SOCIOS_RETIRO_EXIGIR_LIGADO` queda fijo en `true`: un portal viejo no puede confirmar retiros.
- `CAMBIO_CUENTA` exige `ligadura` (identidad 3.0.0) y registrar la cuenta con un código de `RETIRO` da 422 (nucleo-financiero 4.0.0); el cambio de cuenta desde el portal no tiene pantalla.
- En una máquina fuera de UTC fallan comparaciones de fecha en `grupos` y el orden en `CU181`.
- `SOCIOS_RETIROS_HABILITADOS` sigue apagado. No cambia qué operaciones piden código.

## Decisiones y ambigüedades

- La séptima usa identidad 2.44.0 y nucleo-financiero 3.56.0: los dos cambios propios rompen contrato y van como 3.0.0 y 4.0.0; las demás ramas se renumeran en la unión.

## Despliegue

Esquema de la séptima → portal de negocios → `identidad` 3.0.0 → `nucleo-financiero` 4.0.0 → app. La app necesita `aportes` 4.16.0.
Sin variables nuevas propias de esta rama.
