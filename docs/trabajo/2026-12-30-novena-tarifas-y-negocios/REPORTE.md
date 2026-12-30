> **AVANCE: 26 / 26 — 100 %.** Sin CI completa todavía.

# Reporte — novena tanda · tarifas y negocios

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-novena-tarifas-y-negocios-20261230` · PR en borrador #1238
- Peldaño: `TESTED`. No llega a cerrado: falta la CI completa en verde.
- **No fusionar** hasta que exista el paso para obtener la verificación `COMPLETO` (lo arma otro lote): sin él no se aprueba ningún negocio nuevo.

## Completado
| ID | Qué se logró | Cómo se probó | Resultado |
|---|---|---|---|
| H1.S1.M1 | `CATALOGO_EDITAR` recibe 403 en las rutas que cambian un precio (el código ya lo cumplía; se agregó la prueba) | `tarifas:webTest` | PASS |
| H2.S1.M1–M2 | Representante exige `COMPLETO`; quien ya representa figura con verificación pendiente | `publicidad` | PASS |
| H3.S1.M1 | Qué existía del envío: nadie consumía `tarifas.tarifario_en_preaviso` | búsqueda | hecho |
| H3.S1.M2–M3 | `notificaciones` avisa (bandeja y push) una vez por persona y tarifario, por tandas, y emite `aviso_de_tarifario_guardado` una sola vez cuando consta en todas. **Contra un doble de la lista de personas; apagado** | `AvisoDeTarifarioRepositorioTest`, `ConsumidorDeTarifarioEnPreavisoKafkaTest` | PASS |
| H4.S1.M1 | Confirmar un reclamo por una compra lo tienen solo `TESORERIA` y su equivalente `FINANCE_MANAGER` (D6) | prueba con la siembra | PASS |
| H5.S1.M2–M3 | Contabilidad pide anular, Dirección aprueba o rechaza; repetir no duplica; dos firmas a la vez dejan una. Apagado; la factura sigue `VALIDADA` | `CU32AnulacionDeFacturaTest`, `AnulacionDeFacturaWebTest` | PASS |
| H5.S1.M4, M7 | Pantalla de anulación (cuatro estados) y marca del representante | `yarn ng test` (118 archivos, 1094 pruebas) | PASS |
| H5.S1.M6 | Siembra de `dev` y encima la de la rama dos veces: la segunda no cambia nada | `evidencia/siembra-dos-veces.txt` | PASS |
| H5.S1.M1 | Tabla del pedido y `R-TAR-33`: un pedido vivo por factura, dos personas, lo resuelto no cambia | CI de `c848baa7c`: esquema, semillas y prueba de humo | PASS |
| H5.S1.M5 | Siembra, catálogos, Postman y compose al día | 19 verificadores locales; CI: contratos, clientes y bóveda | PASS |
| H6.S1.M1–M2 | La cuota cotiza en cero; el cambio de `aportes`, escrito abajo | `tarifas:integrationTest` | PASS |
| H7.S1.M1 | «Qué grupos afecta» muestra solo grupos sin arrancar y, al proponer o aprobar un monto, de esa moneda | `grupos-que-afecta.spec.ts` | PASS |
| H8.S1.M1 | IVA 13 % e IT 3 % ya se cargaban por `catalogo.impuesto`; quedan marcados provisorios | pruebas de la siembra de impuestos | PASS |

## A medias
ninguna.

## Pendiente
ninguna microtarea sin empezar.

### Contrato que falta para encender el aviso de tarifa
`PersonasALasQueLesRige.pagina(tarifarioId, desde, limite)` → `{ personas: [usuarioId], siguiente }`, hoy sin adaptador (`PersonasSinContrato` falla a propósito). Hace falta:
1. `nucleo-financiero`: listar por páginas los titulares con billetera activa (solo identificadores, cuenta de servicio).
2. `grupos`: decir cuáles de ellos están en grupos con la tarifa congelada.

Después: adaptador HTTP, `NOTIFICACIONES_AVISO_DE_TARIFARIO_HABILITADO=true` y recién entonces `TARIFAS_PREAVISO_DESDE_CONSTANCIA`.

### Cambio que falta en `aportes` (decisión 2)
1. `CU21EmitirOrdenDeCobro.java`: quitar la llamada a `comision.cotizar(...)`; el total de la orden es la cuota, `monto_comision` 0 y `cotizacion_comision_id` nulo. Hoy esa clase **no tiene quién la llame** fuera de las pruebas.
2. Borrar `ComisionDePasanaku.java`, `ComisionDePasanakuPorHttp.java`, la propiedad `aportaya.comisiones.codigo-tarifario` y el pacto `contratos/pactos/aportes-tarifas-cotizar-comision.json`.
3. **No** tocar `AcreditacionDeOrdenDeCobro.java` ni `DevengarComisionDeOrdenCobrada`: las órdenes ya emitidas con comisión se cobran y se asientan como se vieron.

Mientras no se haga, `aportes` sigue cotizando y recibe cero: la orden sale por la cuota.

**CI en rojo por esto:** `CU21ContraTarifasRealTest` (en `aportes`, 3 casos) todavía espera la comisión de 12,50 y recibe 0,00, que es lo decidido. Se actualiza junto con el cambio de arriba, del otro lote; hasta entonces el PR no puede quedar en verde.

## Evidencia
La salida de la CI del PR #1238 es la que vale. En la Mac, antes de subir: `notificaciones:test` 247 y sus dirigidas 17, `tarifas` `test`/`webTest`/`integrationTest` 116/148/385 sin fallos (antes de los últimos ajustes de prueba), backoffice 1094 pruebas, verificadores tocados en verde. Ver `evidencia/`.

## No cubierto
- Nada contra Kafka, Docker ni un servidor desde la Mac. Sin prueba visual de las pantallas nuevas o cambiadas.
- Lint y typecheck del backoffice: los corre la CI.
- El aviso, con una lista grande de verdad: puede superar el intervalo máximo de consumo de Kafka.

## Desvíos del plan
- Se cambiaron dos pruebas fuera del lote que fijaban permisos: `conversaciones` (quién confirma reclamos) e `identidad` (`CargoDireccionRepositorioTest`: Dirección suma la aprobación de anulaciones).
- La anulación pasó de «otra persona de Contabilidad» a Dirección (decisión posterior).
- Se quitó `TARIFARIO_MODIFICADO` de la lista de avisos sin emisor y se actualizaron las cifras de tablas y restricciones en los planes.

## Riesgos residuales
- Ningún negocio nuevo se aprueba hasta que alguien pueda obtener `COMPLETO`.
- En TEST sobra la variable `SOCIOS_KYB_NIVEL_KYC_MINIMO`.
- Las bases ya sembradas conservan el texto viejo de procedencia de los impuestos (la siembra no pisa filas).
- Un rol personalizado que ya tenga `RECLAMO_DE_ENTREGA_CONFIRMAR` lo conserva.

## Decisiones y ambigüedades
1. **Aviso de tarifa**: quien está en un grupo con tarifa congelada y además usa la billetera, ¿recibe el aviso? Recomendación: sí, si lo que sube se cobra fuera del grupo.
2. **Correo del aviso**: la plantilla de correo sembrada pide datos que el evento no trae; hoy sale por la app y el push. Recomendación: sembrar una de correo con el mismo texto de la app.
3. **IVA e IT (contador)**: el código los calcula «según el precio» (IVA contenido = 13/113) y no como 13 % del total (`segun_tipo_calculo` apagado); usa la fecha de la comisión, no la de la factura; rigen desde el día de la siembra, así que una comisión anterior se sigue rechazando. Recomendación: que el contador confirme las tres antes de usar plata real; no se cambió nada.
4. **Grupos por moneda**: un porcentaje (como el recargo) no tiene moneda; ahí no se filtra y la pantalla lo dice. Recomendación: dejarlo así.
5. **Reclamos**: hoy proponen los cargos de soporte. Recomendación: dejarlo así.

## Segunda pasada (rama `claude/f1-novena2-tarifas-20261230`)
| Punto | Qué cambió | Prueba |
|---|---|---|
| 1 | Al aprobar un negocio se vuelve a preguntar el nivel del representante; sin `COMPLETO`, 409 `KYC_REPRESENTANTE`; identidad caída, 503 | `CU143ResolverExpedienteTest` |
| 2 | El IVA de la factura usa la fecha de la factura, también si al cobrar se anotó otro | `CU32MetodoDelIvaTest` |
| 3 | La siembra no retira «confirmar reclamo» si nadie activo de Tesorería puede; lo avisa | `RetiroDeConfirmarReclamoRepositorioTest` |
| 4 | Plantilla `TARIFARIO_MODIFICADO_CORREO` | `AvisoDeTarifarioRepositorioTest` |
| 5 | IVA «por dentro» en la semilla, **provisorio**: 10,50 → IVA 1,37 · IT 0,27 · neto 8,86; con el mismo guion se vuelve a «por fuera» | `CU30ImpuestosDeLaSemillaTest` |

Rojo sin el arreglo y verde con él: [`evidencia/novena2-rojo-y-verde.txt`](evidencia/novena2-rojo-y-verde.txt). Reemplaza lo dicho arriba sobre el IVA y sobre el correo del aviso.

**Riesgos que quedan:**
- Una base ya sembrada (TEST) no cambia de método sola: hay que correr `docs/operacion/cambiar-un-impuesto.sql`, con fecha desde mañana.
- Si el método cambia entre cobrar y facturar, el IVA de la factura no coincide con el anotado al cobrar: Contabilidad tiene que decir cómo se ajusta.
- En una tarifa que sume los impuestos aparte, «por dentro» sube el total (10,00 → 11,84).
- El retiro del permiso no comprueba que la persona de Tesorería tenga segundo factor.

## Tercera pasada (rama `claude/f1-novena3-tarifas-20261230`)

### Completado
- H9.S1.M1–M5 (ver PLAN). En local, con base recién creada: `./gradlew :servicios:tarifas:test :servicios:tarifas:integrationTest` y lo mismo de `cumplimiento`, cada servicio por separado: `BUILD SUCCESSFUL` en los dos (después se agregó una prueba en `CU30ImpuestosDeLaSemillaTest`, corrida sola: `BUILD SUCCESSFUL`).
- Juntos sobre la misma base fallan `CU05*` de `cumplimiento` y `TipoDeCambioRepositorioTest` por filas que deja el otro servicio; por separado pasan.

### A medias
ninguna

### Pendiente
ninguna

### No cubierto
- No se corrió la prueba del backoffice (`bandeja-de-operaciones.spec.ts`, cambió un rótulo) ni la CI completa.
- No se corrieron las suites de otros servicios.

### Riesgos
- Los precios con IVA «aparte» ya publicados no se reescriben (son inmutables) y siguen cobrando así hasta publicar una versión nueva. La consulta para hallarlos está en `docs/operacion/cambiar-un-impuesto.md`. La semilla no tiene ninguno.
- Lo cobrado entre que se corre el guion y la fecha del cambio hay que facturarlo antes de esa fecha; el guion no lo puede impedir.
- Lo ya medido con una cotización de días anteriores queda como está; sus formularios también.

### Preguntas
- **Feriados y fines de semana (Cumplimiento y dueño):** si ese día no hay cotización del Banco Central, ¿con cuál se mide? Hoy la operación sigue, queda «Sin cotización del día» y se completa cuando Tesorería carga a mano la de ese día (dos personas). Cumplimiento la ve, pero no la carga.
- El registro manual de PCC-01 y ROG (CU-41, CU-42) de un día sin cotización se rechaza hasta que se cargue, como antes pasados los 5 días.

## Cuarta pasada (rama `claude/f1-decima3-tarifas-20261230`)

Reemplaza lo dicho antes sobre feriados (la pregunta quedó contestada: rige la última publicada, provisorio).

### Completado
- H10.S1.M1: día hábil, solo la de ese día; fin de semana o feriado nacional, desde el último día hábil (`fn_uif_cotizacion_desde`). La fecha usada queda en `operacion_evaluada_uif.cotizacion_fecha`. Tope de antigüedad: `TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS` (5), **provisorio**.
- H10.S1.M2: ALR-85 (ALTA) para la cotización faltante de hasta `uif_sin_cotizacion_dias` (5, **provisorio**); pasado eso vuelve a ALR-07 (CRÍTICA).
- H10.S1.M3: el guion muestra en `DETAIL` cada cobro y qué falta. Lo devuelto entero ya no frena (nunca se puede facturar). De paso se corrige que leía el estado guardado, que es el de cuando nació el cobro.

### Pruebas
- `cumplimiento` `test` e `integrationTest` sobre base nueva: verde salvo una serie de `CotizacionCorregidaRepositorioTest`, corregida y corrida sola en verde.
- `CU30ImpuestosDeLaSemillaTest`, `:plataforma:comun-pruebas:test`, `testBarrido`: `BUILD SUCCESSFUL`. `probar_con_el_rol.py`: `88 consultas con rol_alarmas: 0 fallas`.

### A medias
ninguna

### Pendiente
ninguna

### No cubierto
- CI completa, ensayo de alarmas con Docker, ensayo de la primera corrida contra una base con datos, resto de `tarifas` y prueba del backoffice.
- La fecha de la cotización queda guardada; **no** se muestra en la pantalla de Cumplimiento.

### Riesgos y preguntas
- Un feriado que falte en `catalogo.dia_no_habil` se trata como hábil: queda pendiente y avisa.
- **Contabilidad:** un cobro incobrable (nunca cobrado) no tiene hoy camino de salida y frena el cambio de método. No se inventó uno.

### Arreglos de la revisión y unión con `dev`
- Tope de antigüedad probado justo dentro (5 días) y justo afuera (6). Con solo un fin de semana pendiente, `tarifas` admite cargar el último día hábil.
- Con `origin/dev` (#1256) unido: `cumplimiento` completo (`test` 112 e `integrationTest` 673, 0 fallas), `tarifas` dirigido (`*Cotizacion*`, `*TipoDeCambio*`, `*CU30*` en integración y `test` entero), `spotlessCheck`, `testBarrido` y verificadores en verde.
