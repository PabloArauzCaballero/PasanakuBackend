# Reporte — unión de los lotes del cien por ciento

> **AVANCE: 5 / 6 — 83,3 %.**

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-union-nube-20261230`
- Peldaño: `TESTED` en la Mac. La CI de la rama no corrió todavía.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Avisos, roles (dos entregas), compras, plata-hecha, recorridos, negocios y `dev` (hasta #1266) | `git grep -cE '^(<<<<<<< \|>>>>>>> )'` | sin salida |
| H1.S1.M2 | Correcciones de las revisiones, incluida la prueba de firmantes por `antesDeAutorizar` y el corte de 24 h del aviso de venta en el local | pruebas dirigidas | en verde |
| H1.S1.M3 | Las rojas, con causa (abajo) | ver abajo | resueltas |
| H1.S1.M4 | Base creada desde `dev` y actualizada, contra base nueva | `pg_dump -s` de las dos y `diff` | `lineas distintas: 0` (31974 líneas); segunda aplicación OK |
| H1.S1.M6 | Suites de los módulos tocados en verde | ver «Evidencia» | en verde, con las tres salvedades de abajo |

## A medias
De la unión: ninguna.

Filas de otros planes que siguen `A MEDIAS`: E13 H1.S3.M3 y H3.S1.M3; E12 H6.S1.M7; tanda-seis H1.S2.M4; hitos `e11-cerrar` H1,
e15 H6, e1-dinero H4 y H4.S2; cierre-e17 H1.S4.M1; negocios H1.S1.M5. El detalle de cada una está en su plan.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | DESCARTADO | La ficha interna (`identidad.usuario_interno`) también la crean la siembra de operadores y muchas pruebas, sin solicitud. Exigirla en la base pide decidir cómo se marca cada camino legítimo. Hoy la regla de dos personas está en la aplicación y en `solicitud_de_ficha` (R-SEG-38) |

## Las rojas, una por una
1. `CU197SiembraTest` («una casilla para todos los roles»): `expected: "SUPER_ADMIN" but was: null`.
2. `RescateSinCorreoRepositorioTest` («con otra casilla que sí manda»): `IllegalArgumentException: Lista de siembra, linea 1: ese rol
   no es del personal interno`.
   - Causa de 1 y 2: la base de prueba se comparte entre clases y `FixturaDeIdentidad.rolGlobal` crea los roles con
     `es_sistema = false`. Si otra clase crea `SUPER_ADMIN` antes, el `ON CONFLICT DO NOTHING` de estas dos no lo corrige y el rol no
     entra en la lista de siembra.
   - Reproducido corriendo `CU134ControlesDeLecturaTest` con las dos: `16 tests completed, 2 failed`, con los dos mensajes de arriba.
     Arreglo: las dos pruebas dejan el rol como el catálogo (`DO UPDATE SET es_sistema = true, retirado_en = NULL`). Sin reintentos.
3. `CU159AntesDeArrancarKafkaTest` (auditoría): `SQLException: Could not create new connection`.
   - Causa: el arnés local de la Mac sustituye el contenedor por una base local y `createConnection` no funciona con ese sustituto.
     Con Testcontainers de verdad: `tests="1" failures="0"`. En la CI la corre el paso «14 · integrationTest».
4. `mi_cuenta_de_cobro_test.dart`, anotada en el reporte de avisos como roja en `dev`: faltaba `--dart-define=PAGOS_DE_PRUEBA=true`.
   Con el define, que es como la corren `test_front.sh` y la CI: `+9: All tests passed!`.

## Antes de desplegar y antes de encender
- **Cumplimiento 6.0.0 es incompatible: backend y backoffice se despliegan juntos.**
- **Un reverso que saca plata de un negocio frenado ahora espera (422 `AP-CU14-15`), aun con todo apagado.**
- Antes de encender el permiso de una sola devolución: **no vence ni se revoca**, y **queda una ventana** entre comprobar que los
  firmantes siguen sin parte y gastarlo.
- Los interruptores siguen apagados.

## Roles: parte para la revisión independiente
- Las 38 rutas de `LECTURA_GENERAL` son `GET` y se dan solo a `ADMIN_PLATAFORMA` y `SUPER_ADMIN`; correo y teléfono del personal
  salen enmascarados; exportar pide `USUARIOS_INTERNOS_EXPORTAR`; la bitácora reservada, `BITACORA_RESERVADA_LEER`.
- Quien pide una ficha no la aprueba: `AP-CU08-04`, control en la aplicación, `ck_solicitud_de_ficha_personas`, disparador R-SEG-38 e
  índice único de pendientes. `revision_de_acceso` solo admite agregar.
- `CU49DesignarOficial` tiene pruebas en verde pero **no tiene ruta HTTP**, y los permisos del designado los pasa quien llama.

## Evidencia
| Módulo | `test` | `webTest` | `integrationTest` | `contractTest` |
|---|---|---|---|---|
| auditoria | 149 | 205 | 267 (1 por el arnés: `CU159`, 1/0 con Testcontainers) | 1 |
| cumplimiento | 112 | 214 | 679 | 13 |
| entregas | 124 | 139 | 459 | 17 |
| identidad | 387 | 305 | 886 | 26 |
| kyc | 28 | 125 | 107 | 15 |
| notificaciones | 258 | 112 | 479 | 1 |
| nucleo-financiero | 327 | 279 | 1625 (2 por el arnés: `CU41EnElUmbralPorHttpTest`, 2/0 con Testcontainers) | 51 |
| publicidad | 268 | 269 | 710 | 31 |
| plataforma:comun-pruebas | 84 | — | — | 121 |
| plataforma:comun-web | 148 | — | — | — |

Son pruebas corridas; 0 fallas salvo lo anotado. `testBarrido` y `spotlessCheck` de esos módulos en verde. Backoffice: `test:front` 401
archivos y 2945 pruebas, `test:a11y` 59 y 142; lint en verde antes de unir el último `dev`. `scripts/verificar_*.py` en verde y
`registrar_esquemas.py extraer --verificar` con 0 derivas.

El arnés de `CU41`: la prueba agrega `&options=` a la dirección de la base, y la dirección de la base local no trae `?`
(`database "…&options=-c role=svc_nucleo_financiero" does not exist`).

En la corrida final salieron además dos rojas propias, ya corregidas: tres rutas nuevas sin declarar en `SalidasDeDineroDeclaradas`
(121 pruebas, 1 falla; después 121/0) y un archivo de prueba de 328 líneas.

**Para revisar:** `aprobarPermisoDeDevolucion` quedó en `EXCEPTUADAS` (habilita una salida que mueve otro acto);
`pedirPermisoDeDevolucion` y `declararSinVinculo`, en las que no sacan plata.

## No cubierto
- `dev` #1267 y #1268: no se unieron, porque tocan Java y obligaban a repetir suites.
- La CI de la rama. El servidor de TEST. El envío real por Gmail. Goldens (se generan solo en Linux). Suites de Flutter completas.
- Los guiones de ciclo actualizados no se corrieron.
- Las suites de integración corren contra una base local, no contra Testcontainers (salvo `CU159AntesDeArrancarKafkaTest`); las que
  necesitan Kafka quedan para la CI.

## Desvíos del plan
- El plan se escribió al cierre.
- Durante la unión se llegó a confirmar una marca de conflicto en `RetiroDeConfirmarReclamoRepositorioTest`; corregida en `426549fc6`.
- `CU14PermisoDeDevolucionTest` pasaba las 300 líneas: se separó en dos clases con una base común.

## Riesgos residuales
- La dirección de Gmail es configurable en `notificaciones` y no está restringida a los hosts de Google.
- En esta Mac hay un simulado viejo escuchando en el puerto 4010, ajeno a este trabajo.

## Decisiones y ambigüedades
- Para el dueño, sin cambios hechos: los valores de `FrenoDeIngreso` y los pares de roles incompatibles.
