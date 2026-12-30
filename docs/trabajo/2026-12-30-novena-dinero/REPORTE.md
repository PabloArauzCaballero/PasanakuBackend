> **AVANCE: 29 / 31 — 93,5 %.** A medias: reembolso de transferencia y tarjeta (M10) y la pantalla del reclamo sin mirar en un equipo (M23). **Todo interruptor sigue apagado.**

# Reporte — Novena tanda, lote «dinero»

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Ramas: `claude/f1-novena-dinero-20261230` (primera vuelta, entra con el PR #1242) y `claude/f1-novena2-dinero-20261230` (segunda)
- Peldaño: `TESTED` (pruebas dirigidas, contratos y web en la Mac). Nada se ejercitó en un entorno corriendo.

**Corrección a la primera vuelta:** el reparto de recargos (M4) figuraba como completado y estaba **A MEDIAS**: solo podía anotarlo un grupo perfecto, que no tiene recargos. Lo conecta M12.

## Completado — arreglos de la revisión
Salidas en `evidencia/` (`revision-gates.txt` y una por microtarea). Todo en la Mac, sin Kafka y sin CI todavía.

| ID | Qué se logró | Prueba |
|---|---|---|
| M25 | La reposición emite `aportes.recargo_repuesto` y avisa; una sola vez por recargo. Los anulados antes de este cambio no tienen la marca y quedan como estaban | `M20-recargo-suspendido.txt`, `M21-oyente-del-aviso.txt` |
| M26 | No se repone con la cuota anulada, condonada, exonerada, reprogramada, cubierta, desestimada o sin atraso real; se consultan solo los de esa persona | `M20-recargo-suspendido.txt` |
| M27 | Cada negocio deudor necesita su aviso (columna `socios_representados`) | `M22-aviso-al-representante.txt` |
| M28 | Con el caso cerrado no se pide aviso | idem |
| M29 | Aviso propio `RESTITUCION_DE_NEGOCIO_HABILITADA` y la tarjeta de la app dicen que el cobro es del negocio | `M21-oyente-del-aviso.txt`, `revision-gates.txt` |
| M30 | Ver y reclamar un cobro de negocio pregunta a `publicidad` si todavía representa; si no contesta, se rechaza y se reintenta | `M22-aviso-al-representante.txt` |
| M31 | Evidencia versionada | `evidencia/*.txt` |

## Completado — tercera pasada (`claude/f1-decima3-dinero-20261230`)
| ID | Qué se logró | Prueba (en la Mac, sin Kafka) |
|---|---|---|
| M20 | Suspensión y vuelta atrasadas, en ese orden: al anotar la vuelta se repone lo anulado de más | `CU21RecargoSuspendidoTest`: dos fallan sin el arreglo y pasan con él |
| M21 | `notificaciones` escucha `restitucion_por_avisar`, guarda el aviso y contesta `aviso_guardado` con la fecha; el núcleo la anota. Un solo plazo: `DIAS_HABILES_DE_DESCARGO` (5) | `AvisoDeAnulacionRepositorioTest.elAvisoPrevioDelCobro`, `CU245AvisoYReclamoTest` |
| M22 | Billetera de un negocio u organización: `publicidad` dice quiénes manejan su caja y a cada uno le sale el aviso; sin eso no se cobra | `CU245AvisoYReclamoTest.alNegocioSeLeAvisaASuRepresentante`, `CobroAUnNegocioRepositorioTest` |
| M24 | Consulta de solo lectura de lo cobrado sin asiento (`docs/operacion/cobros-sin-asiento.sql`) | corre; 0 filas en la base de prueba |
| M11 | Capturas del reparto miradas: tres anchos, claro y oscuro, cinco estados, con el servidor **simulado** | `evidencia/M11-capturas.txt` (los PNG no se versionan) |

## Completado — segunda vuelta
| ID | Qué se logró | Prueba |
|---|---|---|
| M12 | El sobrante se anota y se reparte dentro del cierre del ciclo; sin las dos firmas no cierra | `CUCierreDelCicloTest.cierreConRecargos` |
| M13 | Si el importe cambió, la cifra nueva queda anotada, no se mueve plata y se vuelve a preparar | `CU29RecargosSobrantesTest.elImporteCambia` |
| M14 | La entrega de lo recuperado nunca se omite en silencio: varios destinatarios se reparten en proporción; sin destinatario queda listada; la billetera inactiva no impide registrar el cobro; una tarea entrega lo autorizado con el interruptor apagado | `CU245EntregaDeLoRecuperadoTest` |
| M15 | Suspensión avisada tarde: los recargos sin pagar posteriores se anulan una vez | `CU21RecargoSuspendidoTest.avisoTarde` |
| M16 | Consulta de solo lectura de quién tiene hoy permisos incompatibles juntos | `CU08PermisosIncompatiblesJuntosTest`, `docs/operacion/permisos-incompatibles-juntos.sql` |
| M17 | Las deudas vivas se cuentan como sistema | `CU29RecargosSobrantesTest` |
| M18 | Prepara `REPARTO_RECARGOS_PREPARAR` (Tesorería, Finanzas), autoriza Contabilidad | `RepartoDeRecargosWebTest`, `SegregacionDeFuncionesTest`, `CU08ParesIncompatiblesTest` |
| M19 | Pruebas de la pantalla del reparto | `reparto-de-recargos.spec.ts` |
| M6 | Aviso y reclamo antes de cobrar: sin aviso guardado, con plazo corriendo o con reclamo abierto no se autoriza; resuelve alguien sin parte en el caso. Apagado (`RESTITUCION_AVISO_PREVIO_HABILITADO`) | `CU245AvisoYReclamoTest` |

## Completado — primera vuelta
| ID | Qué se logró | Evidencia |
|---|---|---|
| M1 | Tesorería pide y Contabilidad aprueba; quien tiene un permiso no puede tener el otro | CI: corredores (CU245, `CU08ParesIncompatiblesTest`) |
| M2 | Cuenta suspendida: vence sin recargo; al volver no cuentan los días suspendidos ni hay gracia extra | `CU21RecargoSuspendidoTest` |
| M3 | Un caso de mora anulado se reemplaza por uno nuevo, con su plazo completo | CI: `garantia` CU25 |
| M5 | Lo recuperado entra al saldo de quien lo esperaba, con asiento; apagado y no arranca sin cuentas | `CU245EntregaDeLoRecuperadoTest` |
| M7 | La pérdida la pide Contabilidad y la autoriza Dirección; apagado | `CU245PerdidaWebTest` |
| M8 | La orden de cobro nueva es la cuota, sin comisión; la vieja no cambia | `aportes` CU21* 267/267 local y CI |
| M9 | Cuentas propuestas solo en `local` y `test`; en el real, vacías | tabla de abajo |

## A medias
### M10 — reembolso de pagos de otros canales
- Qué anda: el de QR vuelve al saldo detrás de `REEMBOLSO_DE_OTROS_CANALES_HABILITADO` (apagado). El efectivo al organizador queda fuera: `CanalesDeReembolso` solo admite billetera y QR.
- Qué no anda: transferencia, tarjeta, compensación y fondo no devuelven al saldo.
- Qué falta: decidir cómo se asienta la plata que entra por esos canales. Hoy el núcleo no la anota, y acreditarla crearía saldo sin plata detrás.
- Dónde quedó: sin código nuevo.

### M23 — reclamo del deudor en la app
- Qué anda: ruta `/billetera/cobros-por-reclamar`, `GET /billetera/restituciones/por-reclamar` (nucleo-financiero 4.8.0), cargando, vacío, error y datos; presentar el reclamo sin perder lo escrito. Se llega desde el aviso.
- Qué no anda: no hay entrada desde la billetera; no se miró en un equipo ni hay goldens.
- Qué falta: capturarla en un equipo o en Linux, en claro y oscuro.
- Dónde quedó: `apps/movil/lib/pantallas/billetera/`, `apps/movil/lib/dominio/cu245_cobros_por_reclamar.dart`.

## Pendiente
ninguna

## El aviso y el reclamo
- Cadena: `restitucion_por_avisar` → `notificaciones` → `aviso_guardado` → núcleo. Para un negocio, antes: `restitucion_de_negocio_por_avisar` → `publicidad` → `publicidad.restitucion_de_negocio_por_avisar` → núcleo.
- Cada oyente está probado por separado; la cadena **con Kafka no se ejercitó**. El interruptor `RESTITUCION_AVISO_PREVIO_HABILITADO` sigue apagado.
- Si la cuenta está bloqueada por seguridad no se guarda el aviso y nadie lo vuelve a pedir: ese cobro queda frenado.
- Negocio sin nadie que maneje su caja: queda frenado y solo lo dice la bitácora.
- Billetera de grupo (sin persona ni negocio): sigue sin poder cobrarse.
- Quien representa y además debe por lo suyo en el mismo caso recibe un solo aviso, el personal, y con él cuenta también por el negocio.
- La representación vigente se comprueba al ver y al reclamar, no al autorizar el cobro: si a quien se avisó deja el negocio, su aviso vencido sigue valiendo y nadie más se entera salvo que vuelva a pedirse el cobro.
- Si se repone un recargo y después otra suspensión lo vuelve a anular, no sale un segundo «lo quitamos».
- El aviso de un recargo anulado por suspensión usa el texto del descargo aceptado («aceptamos lo que nos contaste»): es anterior a esta vuelta y queda por corregir.
- Las pruebas nuevas no se corrieron contra el código anterior.
- Contabilidad ve y resuelve los reclamos.
- Las **devoluciones** pendientes a un negocio no tienen aviso nuevo: solo el cobro.

## Cuentas propuestas para el contador
| Cuenta lógica | Cuenta del plan | Para qué | Asiento de ejemplo (Bs 30) |
|---|---|---|---|
| RESTITUCION_COBRADA | 1.1.02 Bancos recaudadores | La plata recuperada que entra | D 1.1.02 30 / H 2.1.05 30 |
| RESTITUCION_POR_DEVOLVER | 2.1.05 (propuesta, en la configuración de `local` y pruebas; el plan de cuentas sembrado **no la tiene**, así que en `local` registrar un cobro falla hasta crearla) | Recuperado sin entregar | Entrega: D 2.1.05 30 / H 2.1.01 30 |
| RESTITUCION_PERDIDA | 5.2.01 Pérdidas por riesgo operativo | Lo que se da por perdido | D 5.2.01 30 / H 2.1.05 30 |

En el entorno real las tres están vacías. USD sin definir.

## Plata (regla 91.6)
- Entrega: D custodia puente / H persona (`AJUSTE_OPERATIVO`), asiento D POR_DEVOLVER / H saldo de personas. Reparto de recargos: D fondo de garantía / H saldo de personas.
- Cuadre: `unaSolaVezYCuadrando` suma debe = haber = 30,00; el cierre con recargos exige que lo devuelto cuadre.
- Idempotencia: reparto `uq_devolucion_fondo_participante`; entrega, clave `restitucion-entrega:<acto>`; anulación de recargos, marca en `evento_consumido`.
- Redondeo: hacia abajo; los centavos sobrantes van por orden de identificador.
- Reversa: un recargo anulado por suspensión no tenía asiento (generarlo no asienta), así que no hay contra-asiento. La reversa de una entrega hecha **no existe**.

## Evidencia
Corridas en la Mac antes de los últimos ajustes: contratos de `garantia` y `nucleo-financiero`, web, CU-245. **Sin correr en la Mac, quedan a la CI:** `CU245AvisoYReclamoTest.porHttpConElRolDelServicio` y `.laBaseCuidaElAviso`, las pruebas web de reclamos, y en el portal los reclamos y el último cambio del reparto. `CargoDireccionRepositorioTest` falló en la Mac porque no existe su base `cargo_direccion`.

**Tercera pasada, en la Mac, todo verde:** `testBarrido`, `comun-pruebas` (`contractTest` y `test`), `CU245AvisoYReclamoTest`, `CU21RecargoSuspendidoTest`, `AvisoDeAnulacionRepositorioTest`, `CobroAUnNegocioRepositorioTest`, `flutter analyze`, `cobros_por_reclamar_test.dart` (5/5), pruebas de destinos de la app, verificadores. **No corridas:** las suites completas, nada con Kafka, la CI (commits con `[skip ci]`).

## No cubierto
- App en un equipo y sus capturas; backoffice contra un servidor real.
- Kafka (no hay Docker en la Mac): el oyente de acceso y el aviso.
- Fondos ya cerrados con recargos dentro no se vuelven a repartir.
- Varias entregas parciales pueden mover ±1 centavo entre destinatarios.

## Correcciones de la revisión
La anulación por suspensión cubre solo el tramo hasta la vuelta (`CU21RecargoSuspendidoTest`, 7/7 en la Mac). El trabajo de entregas recorre todos los pendientes y los que quedan se ven en `docs/operacion/restituciones-por-entregar.sql`. La entrega no arranca sin el aviso previo. `porEntregar` corre como sistema: sin cambio. Lo de `nucleo-financiero` lo prueba la CI.

## Desvíos del plan
En la primera vuelta `PLAN.md` se escribió después de empezar. Se tocó `identidad` (otro lote): permisos nuevos, sus pruebas y el informe de incompatibles.

## Riesgos residuales
- El modelo A sigue sin quien inicie el cierre del ciclo (`grupos.ciclo_cerrado` sin oyente en `garantia`): el reparto queda conectado, pero nadie lo dispara solo.
- R-SEG-32 impide devolver `FONDO_ADMINISTRAR` a los administradores; `REPARTO_RECARGOS_PREPARAR` no está en esa lista.
- Una reversa de solo recarga no tiene destinatario: la tarea la reintenta y la lista en cada corrida.
- Con un solo contador que además participó en el caso, nadie aprueba ni resuelve.
- Recargo en el reverso sin persona detrás de la billetera: con el aviso encendido no se puede cobrar.

## Decisiones y ambigüedades
| Pregunta para el dueño | Recomendación |
|---|---|
| Billetera de grupo, sin negocio ni persona: ¿a quién se le cobra y avisa? | A nadie por ahora: resolverlo a mano |
| Transferencia y tarjeta: ¿cómo se asientan al entrar? | Definirlo con el contador antes de reembolsarlas |
| ¿Se abre la cuenta 2.1.05? | Sí |
| ¿Los administradores pueden recibir «preparar reparto»? | No: sumarlo a R-SEG-32 |
