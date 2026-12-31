> **AVANCE: 6 / 6 — 100 %.** Queda una prueba del portal en rojo que ya falla igual en `dev` (es de `garantia`, ver «No cubierto»).

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/final-e17-20261231`, desde `dev` 2781f20521 y con `dev` 7e5808b443 unido.
- Peldaño: `TESTED` en el servidor y en el portal. Nada se probó con los servicios levantados juntos ni en un ambiente desplegado.

## Los seis commits de la fila
Ninguno estaba en `dev` ([búsqueda](./evidencia/busqueda-en-dev.txt)).

| Commit | Qué agrega | Resultado |
|---|---|---|
| 593a0fb7ae | Permisos sin cargo y retiro de concesiones | **No se aplicó** (abajo) |
| 75d0bf8729 | A un proveedor de pago lo activa otra persona | Escrito (R-TAR-34) |
| 8971ec12dd | Devengar y reintentar a mano con segunda persona | Escrito (R-INV-11) |
| f4d6366e83 | Cambio de administrador entre dos personas | Escrito (R-GRP-27), con la corrección de 243671f1ed: un pedido viejo no revive |
| 9aa67b91a3 | Ver lo que espera y rechazarlo | Escrito en los tres |
| d840bcd1b1 | Una sola bandeja en el portal | Escrito sobre la pantalla actual |

No fue cherry-pick: se trajo el código fuente por partes, se resolvió a mano y se rehízo lo generado.

### Diferencias con los commits originales
- **No hay permisos nuevos ni cambia ningún cargo.** Los originales creaban `PROVEEDOR_PAGO_ACTIVAR`, `INVERSIONES_APROBAR` y
  `GRUPO_SUSTITUCION_APROBAR` y se los daban a `ADMIN_PLATAFORMA`. Eso no tiene decisión escrita, y los dos primeros chocan con
  la D-1 (2026-12-27): el administrador general no mueve plata. Aquí aprueba **otra persona con el mismo permiso** que se usa
  para pedir; la segunda persona la exigen el servicio y la base por identidad.
- Números de regla y de error nuevos, porque R-TAR-31 y AP-CU99-07 ya se usan en `dev`.
- El rol de sesión aceptado para sustituir sigue siendo solo `BACKOFFICE` (el original sumaba `ADMIN_PLATAFORMA`).

### Por qué 593a0fb7ae no entra
- `REPUTACION_CALCULAR` y `RESENA_MODERAR` (c53b0641e8, 2026-12-27) son los permisos que hoy piden esas rutas
  (`ReputacionController.java:93,113,135,192,252`), con cargo (`SOPORTE`, `MODERADOR_CONTENIDO`). El commit las pasaba a permisos sin cargo.
- El commit dejaba `TESORERIA_OPERAR` sin ningún cargo porque «ninguna operación lo pide». Hoy lo piden muchas rutas de `aportes`,
  `nucleo-financiero` y `cumplimiento`: aplicarlo dejaría a Tesorería sin poder usarlas.
- Además agrega y quita concesiones a cargos sembrados, y no hay decisión escrita.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Proveedor de pago con segunda persona | `:servicios:aportes:{test,webTest,integrationTest}` | rojo antes; 131, 199 y 638 sin fallos |
| H1.S1.M2 | Inversiones a mano con segunda persona | `:servicios:inversiones:{...}` | rojo antes; 37, 50 y 189 sin fallos |
| H1.S1.M3 | Cambio de administrador con segunda persona | `:servicios:grupos:{...}` | rojo antes; 166, 299 y 600 sin fallos |
| H1.S2.M4 | Bandeja en el portal | specs, a11y, typecheck, lint, playwright | ver [m4-portal.txt](./evidencia/m4-portal.txt) |
| H2.S1.M5 | 593a0fb7ae explicado | — | arriba |
| H2.S1.M6 | Verificación completa | ver [verificacion-final.txt](./evidencia/verificacion-final.txt) | en verde, salvo lo declarado |

## A medias
ninguna

## Pendiente
ninguna de este plan. De la lista de E17 quedan fuera de esta fila: el vencimiento a 7 días de un pedido de cambio de
administrador y 96a08365a8, a0591745b5, ba99469746, 32777a9098, 7d98c8e87b.

## Evidencia
`evidencia/`: rojos y verdes por parte, `contratos-barridos.txt`, `verificacion-final.txt`, `busqueda-en-dev.txt` y tres
capturas con datos sintéticos (servidor simulado).

## No cubierto
- **Prueba roja ajena:** `tareas-por-rol.spec.ts` marca `POST /garantia/partidas-a-aclarar/{partidaId}/propuesta` y
  `/autorizacion` sin pantalla. Falla igual en `dev` 2781f20521 sin estos cambios. No se tocó (es de otro lote). Con esas dos
  líneas puestas de forma temporal, la prueba pasa. **La CI de esta rama puede salir en rojo por esto.**
- No se levantaron los servicios juntos: ni llamada real del portal al servidor, ni Kafka, ni humo de Postman, ni imágenes.
- La app móvil no se corrió (no se cambió; en los clientes Dart solo cambian dos archivos índice).
- Las pruebas del portal no se vieron en rojo antes: la pantalla se portó junto con ellas.

## Desvíos del plan
- Pruebas web que usaban el permiso de pedir como ejemplo de «no puede aprobar» usan ahora otro permiso: el 403 se sigue exigiendo.
- Al verificar el portal, un `git checkout` mío devolvió los cambios sin commitear de `apps/backoffice/src` a `HEAD`. Se rehicieron
  con el mismo parche y guion, y se volvió a correr todo. No afectó nada ya commiteado.

## Riesgos
- **Con una sola persona no se completa nada.** Cada acto necesita dos personas con el permiso. El cambio de administrador hoy
  solo lo tiene `ADMIN_PLATAFORMA`: hacen falta dos.
- **Contratos incompatibles:** `aportes` 6.0.0 (el alta exige `motivo` y contesta apagado), `inversiones` 2.0.0 (responden 202),
  `grupos` 4.0.0 (la sustitución queda pedida).
- **Despliegue:** `sql/aplicar.sql` antes que los servicios. Un proveedor apagado de antes no se puede activar: no dice quién lo
  dio de alta.
- **Choque probable con la cuota por QR** (`claude/cien-qr-cierre-20261230`): ambos tocan `aportes.yaml` (versión),
  `docs/Restricciones.md` y `restricciones.sql`. No se tocó orden de cobro ni QR.

## Cierre de la revisión (rama `claude/f1-e17-cierre-20261231`)

Parte de `claude/final-e17-20261231` 2ba7a757ae y une `claude/f1-tren-20261231`. Plan:
[2026-12-31-e17-cierre](../2026-12-31-e17-cierre/PLAN.md).

| Punto | Qué quedó | Visto en rojo | Visto en verde |
|---|---|---|---|
| 1 · semilla de `QR_INTEROP` | La base nueva de desarrollo se vuelve a sembrar. Un servicio no puede ponerle autor a un proveedor que no lo tiene | `R-TAR-34` al sembrar una base vacía | base vacía dos veces y base de `dev` actualizada: salida 0 |
| 3 · firma y administrador | Un servicio firma solo a nombre de su sesión; `es_organizador` cambia solo con la sustitución escrita en la misma transacción, o al crear el grupo | 3 pruebas de aportes, 5 de grupos y 3 de inversiones ([salida](../2026-12-31-e17-cierre/evidencia/firma-en-rojo.txt)) | las suites de los tres servicios |
| 4 · motivo | Pasa por `TextoSinDatosPersonales` | no se vio en rojo | `CU68SustitucionRechazadaTest` |
| Retiro | Quien pide retira lo suyo mientras nadie decidió; botón en la bandeja para las tres operaciones | 3 pruebas del portal | 2985 pruebas del portal, 143 de accesibilidad, 12 de navegador |

- `tareas-por-rol.spec.ts`, que abajo figura en rojo, queda **verde** al unir el tren, sin sumar líneas a `tareas-que-no-cierran.txt`.
- `aportes.yaml` queda en 6.0.0, con las entradas 6.0.0 y 5.6.0 en la descripción.

**Supuestos que confirmar con el dueño**
- El retiro usa la misma ruta y las mismas columnas del rechazo: se reconoce porque firma quien pidió. Exige motivo.
- El retiro pide el mismo permiso que rechazar. Si la segunda persona pasa a tener un permiso aparte, quien pide necesita
  poder retirar sin él.
- Un proveedor retirado deja su código usado, igual que uno rechazado.

**Lo que las reglas nuevas no cubren**
- La base confía en la sesión que declara el servicio (`app.usuario_id`, `app.rol`): frena errores y SQL suelto, no a un
  servicio que mienta sobre quién es. La sustitución automática (apagada) corre como sistema y queda permitida.
- `despliegue/ensayos/proveedor_qr_test.sh` contra una base sin los usuarios de desarrollo y con `QR_INTEROP` apagado ya no
  lo enciende: la base lo rechaza. No se corrió contra TEST.

**No probado:** los servicios levantados juntos, Kafka, Docker, humo de Postman, TEST, y la semilla con Docker de la CI.

## Decisiones y preguntas para el dueño
1. ¿Basta con «otra persona con el mismo permiso», o quiere un permiso aparte para aprobar? Si es aparte, ¿a qué cargo?
2. D-1 dice que el administrador general no mueve plata: ¿quién debe poder cambiar administradores además de `ADMIN_PLATAFORMA`?
3. De 593a0fb7ae: ¿se cierran las rutas directas de alta y verificación de negocios, que hoy siguen abiertas con
   `PUBLICIDAD_ANUNCIANTES` y que el commit daba por reemplazadas por el expediente?
4. De 593a0fb7ae: ¿se borra `RETIRO_APROBAR` de las bases viejas? Hoy la siembra ya no lo concede.
5. ¿Los pedidos deben vencer (el original proponía 7 días)?
