# Plan — Los plazos de Cumplimiento avisan antes de vencer y al vencer (condición 266, E18)

- Fecha: 2026-12-26 · Repos afectados: este · Predecesor: ALR-20 (E6, oficios de autoridad) y la cadena de alarmas reservadas
- Rama: `claude/e18-plazos-de-cumplimiento-20261226` · Destino: PRODUCCIÓN, después de TEST · Sin PR hasta que haya turno · Revisa: R4
- Resultado observable: una persona de Cumplimiento ve en una sola pantalla qué vence pronto y qué ya venció, y recibe un aviso en los dos
  momentos sin tener que ir a mirar.
- Kill-test: con una revisión de conocimiento vencida ayer, hoy no le llega ningún aviso a nadie.

## Hechos
- Las consultas de vencidos están en el servicio `cumplimiento` (`RevisionKycRepositorio`, `ReclamoRepositorio`, `RequerimientoRepositorio`,
  `ReporteRegulatorioRepositorio`, `ContinuidadRepositorio`, `MonitoreoLftRepositorio`). Miran solo lo ya vencido y no tienen tope de filas.
- La fecha de la próxima revisión de conocimiento está en `calificacion_riesgo_cliente.proxima_revision`, de la calificación vigente.
- Un reporte regulatorio que nadie generó no tiene fila; su plazo sale del catálogo (`catalogo_reporte_regulatorio.plazo_dias`).
- Los oficios de autoridad ya avisan con ALR-20: antes de vencer y vencidos.
- Una alarma `reservada: true` llega con detalle solo a los roles de Cumplimiento; a sistemas le llega un texto genérico.
- Las alertas de monitoreo sin analista no tienen un plazo definido.

## Alcance
- IN: revisión de conocimiento, reclamos, reportes regulatorios, planes de continuidad y alertas sin analista: aviso antes y al vencer.
  Oficios: en la pantalla, con su alarma de siempre. Pantalla única con los seis.
- OUT: limitar cuentas, abrir expedientes, sancionar o cerrar nada solo. Casos de investigación, hallazgos, diligencias, licencias,
  observaciones y contratos con terceros también tienen fecha: se proponen para otra entrega.
- Ambigüedades:
  - Plazo para tomar una alerta sin analista: **sin definir**. Decidido por la orquestadora (2026-12-26): obligatorio en PRODUCCIÓN, sin
    valor por defecto; en desarrollo y TEST no impide arrancar y la pantalla dice «plazo sin definir». Lo fija Cumplimiento.
  - Con cuántos días avisar antes, por tipo: provisorio y configurable. Lo fija Cumplimiento.
  - Registrar una revisión de conocimiento como hecha no tenía operación ni pantalla (CU-06). La orquestadora pidió hacerla como cierre: es el H2.
  - Si al vencer además se abre un hallazgo de auditoría, como en los incidentes: supuesto, no. A confirmar: Cumplimiento.

## Diseño
1. **Un solo lugar para los números.** Tabla `plazo_de_cumplimiento`, que el servicio escribe al arrancar con su configuración: tipo, días de aviso y, solo para las alertas sin
   analista, horas para tomarla (nula: sin definir). La leen la pantalla y la alarma: no pueden decir cosas distintas.
2. **Una vista en la base** con lo pendiente de cada tipo y su fecha, sin datos de la persona. Días de Bolivia, no `current_date`.
3. **Dos alarmas reservadas**, una para lo que está por vencer y otra para lo vencido, con conteo por tipo. Usan la cadena que ya existe:
   no hay un segundo camino de avisos. Los oficios no se cuentan acá, para no avisar dos veces.
4. **Pantalla** «Plazos» en Cumplimiento: lo vencido primero, cuánto falta y el enlace a donde se resuelve.
5. **Nada cambia solo.** Es lectura: ningún estado, cuenta ni expediente se toca al vencer.

## H1 — Los plazos avisan
**CA:** Dado un plazo de Cumplimiento sin atender, cuando se acerca su fecha y cuando la pasa, entonces una persona de Cumplimiento recibe un aviso, y a nadie más le llega de qué se trata.
**DoD:** suites de `cumplimiento`, comunes y backoffice en verde; ensayo de alarmas con un caso de cada tipo; capturas miradas; verificadores en 0.
**Estado:** HECHO

### H1.S1 — Lo que vence
**CA:** Los seis tipos salen de una sola lectura, con la fecha correcta. **DoD:** `integrationTest --tests '*Plazos*'` en verde. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Catálogo de plazos | Tipo único, días de aviso positivos; la alerta sin analista puede no tener horas y las demás no las llevan | `integrationTest --tests '*Plazos*'` → verde | HECHO |
| H1.S1.M2 | Vista de pendientes | Un caso de cada tipo: lejos no sale, cerca sale por vencer, pasado sale vencido, atendido no sale | el mismo → verde | HECHO |
| H1.S1.M3 | Día de Bolivia | A las 23:59 del día del plazo no está vencido; a las 00:00 siguiente, sí | el mismo → verde | HECHO |
| H1.S1.M4 | Reporte que nadie generó | Un período cerrado sin fila aparece con su fecha límite | el mismo → verde | HECHO |
| H1.S1.M5 | Sin plazo en PRODUCCIÓN no arranca | Sin horas para la alerta: PRODUCCIÓN no levanta y dice qué falta; TEST y desarrollo sí | `integrationTest --tests '*PlazosConfigurados*'` → verde | HECHO |
| H1.S1.M6 | Nada cambia solo | Correr todo con los seis vencidos no modifica ninguna fila ni emite un pedido de limitar una cuenta | el mismo que M2 → verde | HECHO |

### H1.S2 — El aviso
**CA:** Llega antes y al vencer, a Cumplimiento, sin contar de quién. **DoD:** ensayo de alarmas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Conteo para la alarma | Solo cantidades por tipo; el rol de alarmas no puede leer las tablas | `integrationTest --tests '*Plazos*'` → verde | HECHO |
| H1.S2.M2 | Las dos reglas con su procedimiento | Reservadas, con rol y escalamiento de Cumplimiento | `:plataforma:comun-pruebas:contractTest --tests '*Alarmas*'` → verde | HECHO |
| H1.S2.M3 | Ensayo | Un vencido de cada tipo dispara; al atenderlo se resuelve; a sistemas le llega solo el texto genérico | `bash despliegue/ensayos/alarmas/ensayo_alarmas.sh` → ALR-64 dispara, llega a Cumplimiento y se resuelve | HECHO |

### H1.S3 — La pantalla
**CA:** Se ve qué vence y a dónde ir. **DoD:** suites y capturas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Operación de lectura | Paginada, vencidos primero, sin datos de la persona; 401 y 403 | `:servicios:cumplimiento:webTest --tests '*Plazos*'` → verde | HECHO |
| H1.S3.M2 | Pantalla «Plazos» | Cargando, vacío, error y lista; «plazo sin definir» cuando falta | `corepack yarn test:front` y `test:a11y` → verde | HECHO |
| H1.S3.M3 | Prueba visual | Tres anchos y dos temas | `corepack yarn playwright test e2e/visual-plazos.e2e.ts` → verde, miradas | HECHO |

## H2 — Una revisión de conocimiento se registra como hecha
Pedido por la orquestadora el 2026-12-26, como cierre de esta condición: sin esto, una revisión vencida deja la alarma encendida para siempre.

**CA:** Dada una revisión de conocimiento vencida, cuando una persona de Cumplimiento registra que la hizo, con su resultado y su respaldo, entonces sale de los plazos, la próxima fecha se calcula sola y lo registrado no se cambia más.
**DoD:** suites de `cumplimiento`, comunes y backoffice en verde; capturas miradas; verificadores en 0.
**Estado:** HECHO

- La próxima fecha sale de la periodicidad de la calificación, que viene de configuración. No se escribe a mano.
- Registrar no cambia el riesgo, ni la cuenta, ni abre un expediente. Si hace falta algo más, la pantalla lleva a la ficha de la persona,
  donde proponer una medida ya exige a otra persona que decida (CU-134).
- OUT: subir el riesgo con dos firmas. Hoy no existe ese camino: es la condición 295, aparte.
- La comparación automática del perfil (`CU06RevisarConocimiento`) deja de dar la revisión por hecha: la cierra una persona.

### H2.S1 — El registro
**CA:** Queda quién, cuándo, resultado y respaldo, y la base no deja cambiarlo. **DoD:** `integrationTest --tests '*RevisionDeConocimiento*'`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Regla en la base | Una hecha exige persona, día, resultado, fundamento y respaldo; no se edita ni se borra; nadie registra la suya ni firma por otro | `integrationTest --tests '*RevisionDeConocimiento*'` → verde | HECHO |
| H2.S1.M2 | Registrar | Sale de los plazos y de la alarma; la próxima fecha es la misma que calcula la pantalla | el mismo → verde | HECHO |
| H2.S1.M3 | Reintento y dos a la vez | La misma repetida devuelve la que hay; dos personas a la vez dejan una sola | el mismo → verde | HECHO |
| H2.S1.M4 | Nada más cambia | Ni la calificación, ni un evento, ni un pedido de limitar | el mismo → verde | HECHO |
| H2.S1.M5 | Permisos | 401, 403 y 404; ver el detalle deja rastro | `webTest --tests '*Revision*'` → verde | HECHO |

### H2.S2 — La pantalla
**CA:** Desde Plazos se registra, sin perder lo escrito si falla. **DoD:** suites y capturas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Registrar desde Plazos | Cargando, error y formulario; cada error en su campo; sin doble envío | `corepack yarn test:front` y `test:a11y` → verde | HECHO |
| H2.S2.M2 | Prueba visual | Tres anchos y dos temas | `corepack yarn playwright test e2e/visual-plazos.e2e.ts` → verde, miradas | HECHO |

### H2.S3 — Elegir el plan de continuidad
**CA:** Quien registra una prueba de continuidad elige el plan por el nombre de su proceso, sin pegar un identificador. **DoD:** suites y capturas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S3.M1 | Leer los planes | El que vence antes, primero; 401 y 403 | `integrationTest --tests '*PlanesDeContinuidad*'` y `webTest --tests '*AccionesDeCumplimiento*'` → verde | HECHO |
| H2.S3.M2 | Elegirlo en el formulario | Se ve el proceso y su fecha; si no cargan, se puede volver a intentar | `corepack yarn test:front` → verde; capturas miradas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un aviso que repite todos los días se deja de leer | El vencido pasa de largo | La cadena ya agrupa, recuerda y corta; un caso nuevo avisa aparte |
| El aviso cuenta de más | Delata una revisión | Alarma reservada, solo conteos, y la prueba lo mira |
| La cadena de alarmas todavía no está en `dev` | No se puede probar el aviso de punta a punta | Integrar la unión en esta rama, o esperar a que entre |
