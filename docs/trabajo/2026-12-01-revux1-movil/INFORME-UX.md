# Informe UX/UI — app móvil, ciclo central (REV-UX-1)

- Fecha: 2026-12-01/02 · Base: `dev` @ `da44e755` · Rama: `claude/mvp-revux1-movil`
- Destinataria: EJEC-3 («Cobrar mi turno» y mejoras del ciclo). Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu.
- Cómo se observó: Flutter 3.44.8, `flutter build web --profile --no-web-resources-cdn`, servida en
  `localhost:8090`, Chromium/Playwright (un navegador a la vez) contra el simulado `yarn dev:mock`
  (`:4010`). Anchos 360/390/768/1280, tema claro y oscuro (`prefers-color-scheme`), semántica de
  Flutter web habilitada para leer el árbol de accesibilidad.
- **Doble declarado (regla 65):** el simulado devuelve ejemplos degenerados (`limiteDeOrganizar: 0`,
  `estado: "estado"`, `moneda: "mon"`). Para ver estados realistas se interceptaron por red, con la
  forma del contrato `grupos.yaml`/`aportes`, estas respuestas **sintéticas** (no son datos reales):
  `GET /grupos/mis-limites`, `GET /grupos/participaciones`, `GET /grupos/{id}/detalle` (en formación,
  en curso, 503, lento), `POST /grupos/enlace-del-grupo/consultar` (válido, 422),
  `GET /aportes/participantes/{id}/estado`, `GET /cobranza/restricciones/vigentes/{id}` y
  `POST /grupos` (422 con `code: MONTO_FUERA_DE_RANGO`, código **inventado para la prueba**: lo que se
  evalúa es el manejo genérico del 422, no ese código). Las capturas `simulado-*` son con el simulado
  sin doble. Fuente del doble: `evidencia/doble-de-red.js`.
- Criterio de severidad: **Bloqueante** = impide completar un paso del ciclo o induce un error de
  dinero; **Alta** = viola regla 95/91/90 o WCAG 2.2 AA dentro del ciclo; **Media** = fricción o falta
  de claridad; **Baja** = pulido.

## Totales

| Severidad | Cantidad |
|---|---|
| Bloqueante | 3 |
| Alta | 10 |
| Media | 9 |
| Baja | 4 |
| **Total** | **26** |

## Hallazgos (ordenados por severidad e impacto en el ciclo)

### UX-M-01 — Bloqueante — No hay ningún camino en la UI para pagar la cuota
- **Pantalla:** billetera `/billetera/inicio` → «Aportar»; `/pasanaku/mi-estado`; `/pasanaku/grupos/:id`; `/pasanaku/mi-estado?participante=…`
- **Captura:** `evidencia/billetera-inicio-390-claro.png`, `evidencia/grupos-lista-390-claro.png`,
  `evidencia/grupo-curso-390-claro.png` (+`-s1`, `-s2`), `evidencia/mi-aporte-390-claro.png`
- **Qué está mal:** el botón destacado «Aportar» de la billetera abre la lista de grupos
  (`acciones_de_saldo.dart:25` → `pasanaku.miEstado` sin parámetros). Desde la lista se abre el detalle
  del grupo, que **no tiene ninguna acción de pago** (solo «Ver el orden de cobro»); la tarjeta de
  «mi estado» muestra «Deuda vigente Bs 500,00 · Por aportar Bs 500,00» y su único botón es «Invitar a
  alguien a mi grupo». La ruta `/pasanaku/obligaciones/:id/aportar` existe pero **nadie navega a ella**
  (`grep` de `pasanaku.aportar` y `/aportar` en `apps/movil/lib`: solo la declaración en
  `rutas_operacion.dart:75` y el control de acceso). `PantallaDelGrupo` recibe `participanteId` y no lo
  usa (`pantalla_del_grupo.dart:17-22`). El paso central del producto no se puede completar.
- **Regla/heurística:** ciclo central (`pasanaku-app-movil-ux`: siguiente paso claro), Nielsen #7
  (eficiencia), `fintech-ux` (la acción de pago es la primaria cuando hay deuda), regla 95.2.
- **Corrección:** en `TarjetaDeAporte` (y en el detalle del grupo cuando `porAportar > 0`) un
  `BotonPrimario` «Aportar Bs 500,00» que navegue a `pasanaku.aportar` con el `obligacionId` real
  (hace falta que `estado` del participante devuelva la obligación abierta: `obligacionId`, `monto`,
  `moneda`, `vence`). El círculo «Aportar» de la billetera debe ir directo a la obligación más próxima
  (o a un selector si hay varias), no a la lista.

### UX-M-02 — Bloqueante — «Aportar» muestra un monto tomado de la URL, por defecto Bs 0,00, con el botón activo
- **Pantalla:** `/pasanaku/obligaciones/:id/aportar`
- **Captura:** `evidencia/aportar-390-claro.png`, `evidencia/aportar-390-oscuro.png`, `evidencia/aportar-1280-claro.png`
- **Qué está mal:** el importe que se muestra («Aporte de este período Bs 0,00» y el botón naranja
  «Aportar Bs 0,00» habilitado) sale de `state.uri.queryParameters['monto'] ?? '0.00'`
  (`rutas_operacion.dart:77-80`); la pantalla no consulta la obligación. El servidor cobra «el
  pendiente», así que lo mostrado y lo cobrado pueden diferir; y un importe atribuible viaja en la URL.
  Tampoco muestra grupo, vencimiento, saldo disponible ni qué pasa si no alcanza.
- **Regla/heurística:** 91.1.5 (el total sale del dueño, no de una fuente paralela), 90.2.2 (prohibido
  importe atribuible en la URL), 95.2.1 (sin estados de carga/error porque no hay llamada),
  `fintech-ux` (confirmación con monto, destino y saldo resultante).
- **Corrección:** `PantallaAportar` debe leer la obligación por id (provider con `EstadoDePantalla`
  para carga/vacío/error), mostrar `TarjetaDelMontoDelPeriodo` con monto+moneda del servidor, nombre del
  grupo, fecha de vencimiento, saldo de la billetera y «te queda Bs X»; deshabilitar con motivo si el
  pendiente es 0 («Ya pagaste este período») o si el saldo no alcanza (con acción «Recargar»). Quitar el
  query param `monto`.

### UX-M-03 — Bloqueante — Crear grupo fija en silencio 10 cupos, día de cobro 5 e inicio en 7 días
- **Pantalla:** `/pasanaku/grupos/nuevo`
- **Captura:** `evidencia/crear-grupo-390-claro.png` (+`-s1..s3`), `evidencia/crear-grupo-enviando-390-claro.png`
- **Qué está mal:** el formulario pide nombre, monto, periodicidad, orden y permuta. Pero envía
  `cupos: 10` (`pantalla_crear_grupo.dart:20,60`), `diaCobro: 5` (`:61`) y `fechaDeInicio = hoy + 7`
  (`organismos_crear_grupo.dart:154`) sin mostrarlos ni dejar cambiarlos, aunque el contrato los exige
  y admite `cupos` 3–40 y `diaCobro` 1–28. La única pista es «Con 10 personas, cada turno junta…».
  El organizador asume un compromiso de 10 períodos con fecha y día de cobro que no eligió.
- **Regla/heurística:** 91.3 (nada se promete sin que la persona lo vea), 00.1.6 (no cambiar la
  semántica del requisito), `fintech-ux` (compromiso total visible antes de confirmar).
- **Corrección:** agregar al formulario «¿Cuántos son?» (stepper 3–40), «Día de cobro» (1–28) y
  `CampoDeFecha` para el inicio (ya existe en `packages/diseno_flutter/lib/moleculas/campo_de_fecha.dart`),
  y un resumen antes de crear: «10 personas · Bs 500 por mes · 10 meses · empieza el 9/12 · cada uno
  cobra Bs 5.000 una vez».

### UX-M-04 — Alta — El detalle del grupo no dice cuánto, cuándo ni cuánto cobro
- **Pantalla:** `/pasanaku/grupos/:id` (participante, grupo en curso)
- **Captura:** `evidencia/grupo-curso-390-claro.png`, `evidencia/grupo-curso-1280-claro.png`
- **Qué está mal:** solo muestra «Aporte de Bs 500,00 · mensual» y «10 de 10 cupos ocupados». No
  aparece el próximo vencimiento, si ya pagué este período, mi turno con fecha y monto a cobrar, el
  pozo del período ni qué pasa si no pago. El contrato `DetalleDelGrupo` (`grupos.yaml`) no trae ninguna
  fecha (ni inicio, ni vencimiento, ni fecha de turno), así que no se puede pintar sin ampliarlo.
- **Regla/heurística:** criterio del encargo (claridad del dinero: importe, moneda, fecha, qué pasa si
  no pago), `pasanaku-app-movil-ux`, 91.1.5.
- **Corrección:** ampliar `DetalleDelGrupo` (versionado, 96.4) con `proximaObligacion {obligacionId,
  monto, moneda, vence, estado}`, `miTurno {numero, fecha, montoACobrar}` y `pozoDelPeriodo` calculado
  desde el mayor; en la UI, una tarjeta protagonista arriba («Te toca aportar Bs 500 antes del 5/12 ·
  Aportar») y otra «Tu turno: 4.º · cobrás Bs 5.000 el 5/03». Esto es el punto de entrada natural de
  «Cobrar mi turno».

### UX-M-05 — Alta — Los 422 se muestran como «Algo salió mal de nuestro lado» y no se mapean al campo
- **Pantalla:** `/g/:codigo` (enlace inválido o vencido), `/pasanaku/grupos/nuevo` (rechazo al crear)
- **Captura:** `evidencia/unirse-enlace-invalido-390-claro.png`, `evidencia/simulado-enlace-422-390-claro.png`,
  `evidencia/crear-grupo-rechazo-422-390-claro.png`, `evidencia/crear-grupo-rechazo-422-390-claro-s1.png`
- **Qué está mal:** un 422 (regla de negocio: el enlace venció, el monto supera el tope) se presenta como
  falla del servidor, con «Probá de nuevo en un momento» y «Volver a intentar», que no sirve. En crear
  grupo el rechazo es una `Alerta` genérica al pie (`rechazo_al_crear.dart`), no un error en el campo
  «Monto». Positivo: los datos escritos se preservan y el envío doble está bloqueado (1 solo
  `POST /grupos` tras dos toques, ver `evidencia/salida-extra.txt`).
- **Regla/heurística:** 95.2.3 (error accionable), 95.3.2 (errores del servidor al campo),
  `ux-writing-microcopy` (no culpar al sistema por algo que es una regla).
- **Corrección:** distinguir 422 de 5xx en `ErrorPresentable`: para 422 sin código conocido usar el
  `detail` del problem+json o un texto de regla («No se pudo con estos datos: revisá …») sin
  «reintentar»; para el enlace, estado propio «Este enlace ya no sirve. Pedile uno nuevo al
  organizador» con acción «Escanear otro QR». En crear grupo, mapear códigos de monto/nombre a
  `Campo(error: …)` del campo correspondiente.

### UX-M-06 — Alta — Campos de ingreso sin nombre accesible (el placeholder hace de etiqueta)
- **Pantalla:** `/ingreso` (Celular, Contraseña); patrón del átomo `Campo` en todo el sistema
- **Captura:** `evidencia/alta-ingreso-390-claro.png`; árbol en `evidencia/arbol-a11y.txt`
- **Qué está mal:** en el árbol de Flutter web los inputs del ingreso se anuncian como «71234567» y
  «Mínimo 8 caracteres» (el ejemplo), y aparece además un nodo de texto vacío duplicado por campo. Causa:
  `packages/diseno_flutter/lib/atomos/campo.dart:91-109` pinta la etiqueta como `Text` aparte y envuelve
  el `TextField` en `Semantics(label: etiquetaSemantica, textField: true)`; si quien compone no pasa
  `etiquetaSemantica`, el campo queda sin nombre y el `Semantics(textField: true)` agrega un segundo nodo.
- **Regla/heurística:** 95.3.5 (el placeholder no es etiqueta), WCAG 1.3.1 / 4.1.2.
- **Corrección:** en `Campo`, usar `etiqueta` como `InputDecoration.labelText` semántico (o
  `Semantics(label: etiquetaSemantica ?? etiqueta)`) y quitar `textField: true` del envoltorio; con eso
  arreglan todos los formularios a la vez.

### UX-M-07 — Alta — Chips de turno con contraste 1,6–3,8:1 y el color como diferencia principal
- **Pantalla:** `/pasanaku/grupos/:id` (lista de integrantes), `/sorteo` (orden de cobro)
- **Captura:** `evidencia/grupo-curso-390-claro-s1.png`, `evidencia/grupo-curso-390-oscuro.png`, `evidencia/sorteo-390-claro-s1.png`
- **Qué está mal:** el chip «Turno N» pinta texto `Paleta.ink` sobre `ColoresDeTurno` (`tarjeta_de_integrante.dart:146-151`).
  Contraste medido con los tokens: g700 1,61:1, g600 2,01:1, g500 2,83:1, o700 3,56:1, info 3,79:1,
  g400 4,35:1 → **6 de 10 turnos fallan 4,5:1** para texto de etiqueta. «Turno 6» y «Turno 10» son
  ilegibles.
- **Regla/heurística:** WCAG 1.4.3, 95.4.6, `color-systems`.
- **Corrección:** el chip usa fondo neutro (`t.superficie2`) con texto `t.text` y un punto de
  `ColoresDeTurno` como acento (como ya hace la lista del sorteo), o elegir el color de texto por
  luminancia (`ink`/`white`) con verificación ≥4,5:1 en un test de golden/a11y.

### UX-M-08 — Alta — En modo oscuro la cabecera de detalle de grupo y «mi aporte» queda clara
- **Pantalla:** `/pasanaku/grupos/:id`, `/pasanaku/mi-estado?participante=…`
- **Captura:** `evidencia/grupo-curso-390-oscuro.png`, `evidencia/grupo-formacion-390-oscuro.png`, `evidencia/mi-aporte-390-oscuro.png`, `evidencia/mi-aporte-1280-oscuro.png`
- **Qué está mal:** la franja del título («Pasanaku de la oficina», «Grupo») se pinta con el fondo
  claro mientras el resto es oscuro: bloque blanco en la parte superior con texto oscuro. Otras pantallas
  (lista, sorteo, recarga) sí cambian.
- **Regla/heurística:** 95.5.4 (todo componente funciona en los dos temas).
- **Corrección:** la cabecera de esas pantallas debe tomar `Theme.of(context).colorScheme.surface` /
  token de tema (como `PantallaConCabecera`) en lugar del color claro fijo; agregar golden oscuro.

### UX-M-09 — Alta — El sorteo promete «cualquiera puede verificarlo» y no da cómo; «Tú» en rojo de error
- **Pantalla:** `/pasanaku/grupos/:id/sorteo`
- **Captura:** `evidencia/sorteo-390-claro.png`, `evidencia/sorteo-390-claro-s1.png`, `evidencia/simulado-sorteo-1-cupo-390-claro.png`
- **Qué está mal:** el texto dice «Cualquiera puede verificarlo después», pero la pantalla solo tiene
  «Volver al grupo»; la verificación (`/pasanaku/sorteos/:id/verificar`) solo se alcanza desde
  `pantalla_turno.dart:103`. El puesto propio se pinta con `t.errTexto` (`orden_de_cobro.dart:69-70`):
  rojo = «algo está mal» en una app de plata. Tampoco hay fecha ni monto por turno.
- **Regla/heurística:** confianza/transparencia (`sorteo-transparencia`, `transparency-reputation`),
  95.4.6, semántica del color en `pasanaku-diseno`.
- **Corrección:** `BotonSecundario` «Comprobar este sorteo» que abra `pasanaku.verificarSorteo` con el
  `sorteoId` del detalle; el puesto propio con `t.acento`/negrita + etiqueta «(vos)», nunca `errTexto`;
  cada fila «4.º · Tú · cobrás el 5/03 · Bs 5.000».

### UX-M-10 — Alta — «Mi aporte» dice «Estás al día» con deuda y restricción a la vez, y la acción principal es «Invitar»
- **Pantalla:** `/pasanaku/mi-estado?participante=…`
- **Captura:** `evidencia/simulado-mi-aporte-contradictorio-390-claro.png`, `evidencia/mi-aporte-390-claro.png`
- **Qué está mal:** con la respuesta del simulado (`alDia: true`, `porAportar: 4.44`, restricción
  vigente) la tarjeta muestra a la vez «Al día / Estás al día», «Por aportar Bs 4,44» y «Tenés una
  restricción vigente. Se levanta pagando Bs 4,44». No hay fecha de vencimiento ni botón para pagar; el
  único botón primario es «Invitar a alguien a mi grupo».
- **Regla/heurística:** consistencia (Nielsen #4), `fintech-ux`, criterio «qué pasa si no pago».
- **Corrección:** una sola fuente de estado, con prioridad restricción > vencido > por vencer > al día;
  el titular se calcula a partir de ella. CTA primario «Aportar Bs X» (UX-M-01) y «Invitar» pasa a
  secundario o al detalle del grupo. Mostrar «vence el …» y la consecuencia («si no pagás hasta el …,
  se usa el fondo de garantía y queda registrado»).

### UX-M-11 — Alta — Detalle del organizador: tres botones primarios iguales y «Iniciar sorteo» habilitado sin cupos
- **Pantalla:** `/pasanaku/grupos/:id` (organizador, grupo sin firmar)
- **Captura:** `evidencia/simulado-grupo-botones-390-claro.png`, `evidencia/grupo-formacion-390-claro.png`
- **Qué está mal:** «Leer y firmar el reglamento», «Iniciar sorteo» e «Invitar a alguien a mi grupo»
  son tres `BotonPrimario` verdes iguales apilados; no se sabe cuál va primero. «Iniciar sorteo» está
  habilitado con «0 de 1 cupos ocupados» y la firma pendiente (viene de `puedeSortear` del simulado,
  pero la UI no lo cruza con el aviso que ella misma muestra). Con el doble en formación la jerarquía
  sí mejora (un primario + un secundario), lo que confirma que depende de los flags.
- **Regla/heurística:** un primario por vista (`ui-quality-review`), prevención de errores (Nielsen #5).
- **Corrección:** un solo `BotonPrimario` según el siguiente paso (firmar → invitar → iniciar → sortear);
  el resto como `BotonSecundario`/enlace; «Iniciar sorteo» deshabilitado con motivo visible mientras
  haya firmas pendientes.

### UX-M-12 — Alta — Límite 0 produce «Ya organizás 0 grupos, el máximo» y bloquea crear y unirse
- **Pantalla:** `/pasanaku/mi-estado` (Tus grupos)
- **Captura:** `evidencia/simulado-mis-grupos-limite0-390-claro.png`
- **Qué está mal:** con `limiteDeOrganizar: 0` y `limiteDeParticipar: 0` (valores válidos del
  contrato: p. ej. cuenta sin verificar) los dos botones se deshabilitan con un texto falso («Ya
  organizás 0 grupos, el máximo. Cuando uno termine…») de `textos_invitacion.dart:13-15`. Además el
  contador dice «Participás · 0 de 0» con un grupo listado debajo (cuenta de `mis-limites` contra lista
  de `participaciones`).
- **Regla/heurística:** 95.2.2 (el vacío/bloqueo orienta), `ux-writing-microcopy`.
- **Corrección:** si el límite es 0, explicar la causa real y el desbloqueo («Para organizar, verificá
  tu identidad» + acción); contar a partir de la lista mostrada o mostrar solo una fuente.

### UX-M-13 — Alta — La invitación no da lo necesario para decidir comprometer plata
- **Pantalla:** `/g/:codigo` (enlace válido)
- **Captura:** `evidencia/unirse-enlace-valido-390-claro.png`, `evidencia/unirse-enlace-valido-1280-claro.png`
- **Qué está mal:** muestra nombre, «Aporte de Bs 500,00 · mensual» y «Quedan 3 cupos libres». Falta:
  cuántos son en total (= cuántos períodos me comprometo), cuándo empieza, día de cobro, quién organiza,
  cuánto cobro en mi turno y qué pasa si no pago. El contrato `DetalleEnlaceDelGrupo` no trae esos datos.
  El texto «Qué pasa al pedir unirte» habla del nombre, no del compromiso de dinero.
- **Regla/heurística:** `fintech-ux` / `cro` (decisión informada antes de comprometer), 91.3.
- **Corrección:** ampliar `DetalleEnlaceDelGrupo` (cupos totales, inicio, día de cobro, organizador con
  etapa) y pintar un resumen de compromiso: «10 meses · Bs 500 por mes · total Bs 5.000 · cobrás Bs 5.000
  una vez · empieza el 9/12», con el reglamento accesible antes de «Pedir unirme».

### UX-M-14 — Media — Con el texto al 200 % se truncan opciones y el pie fijo tapa el contenido
- **Pantalla:** billetera, detalle de grupo, crear grupo, recargar
- **Captura:** `evidencia/texto200-recargar-390-claro.png`, `evidencia/texto200-billetera-390-claro.png`,
  `evidencia/texto200-crear-grupo-390-claro.png`, `evidencia/texto200-grupo-curso-390-claro.png`
- **Qué está mal:** «Transf…» en el selector de medio de pago; «Estás en 1…» cortado en la billetera;
  el chip «Turno 1» cortado; en crear grupo y recarga el pie fijo (botón + leyenda) ocupa ~1/4 de la
  pantalla y tapa el aviso «El saldo no cambia al instante»; la etiqueta «Movimientos» de la barra no
  escala.
- **Regla/heurística:** WCAG 1.4.4 / 1.4.10, `frontend-accessibility`.
- **Corrección:** selector segmentado que pase a columna/`Wrap` cuando no entra; fila de grupos con
  `Flexible` y 2 líneas; pie fijo que se vuelva parte del scroll cuando `textScaler > 1,3`; barra de
  pestañas con escala acotada pero no fija.

### UX-M-15 — Media — Crear grupo no marca el error en el campo
- **Pantalla:** `/pasanaku/grupos/nuevo`
- **Captura:** `evidencia/crear-grupo-invalido-390-claro.png`
- **Qué está mal:** con nombre «Ab» y monto vacío ningún campo se señala; solo hay una leyenda global
  bajo el botón deshabilitado («Escribí un nombre de 3 letras o más y el monto…»).
- **Regla/heurística:** 95.3.1 (error asociado a su campo).
- **Corrección:** validar al salir del campo y pasar `error:` al `Campo` de nombre y de monto
  (`Campo` ya lo soporta); mantener la leyenda del botón como resumen.

### UX-M-16 — Media — Indicador de foco de teclado débil
- **Pantalla:** billetera (círculos de acción), crear grupo (opciones de periodicidad)
- **Captura:** `evidencia/teclado-foco-billetera-390-claro.png`, `evidencia/teclado-foco-crear-grupo-390-claro.png`
- **Qué está mal:** el foco es un relleno gris tenue (halo detrás de «Aportar», fondo gris en
  «Semanal»), sin contorno; con poco contraste frente al fondo `cloud`.
- **Regla/heurística:** 95.4.7, WCAG 2.4.7 / 2.4.11.
- **Corrección:** `focusColor`/anillo de foco del tema con contorno de 2 px en `t.acento` (≥3:1), aplicado
  en `BotonCircular` y en las tarjetas de opción.

### UX-M-17 — Media — La apertura de marca reaparece al cambiar a ancho de tablet
- **Pantalla:** cualquiera (observado en registro y sorteo)
- **Captura:** `evidencia/apertura-repetida-768-oscuro.png`, `evidencia/apertura-repetida-sorteo-768-oscuro.png`
- **Qué está mal:** al pasar de 390 a 768 (rotar una tablet, pantalla dividida) vuelve a aparecer la
  animación de apertura «AportaYa» tapando la pantalla al menos 1,2 s; a los 2,5 s ya no está
  (`evidencia/grupos-lista-768-claro.png`). Interrumpe a quien está a mitad de un formulario.
- **Regla/heurística:** 95.5.2 (sin movimiento no pedido), `pasanaku-movimiento`.
- **Corrección:** la apertura se muestra una sola vez por arranque (bandera en el estado de la app, no
  dependiente del `LayoutBuilder`/breakpoint).

### UX-M-18 — Media — En tablet y escritorio la app es una columna de teléfono con márgenes vacíos
- **Pantalla:** todas a 768 y 1280
- **Captura:** `evidencia/grupos-lista-768-claro.png`, `evidencia/crear-grupo-1280-claro.png`, `evidencia/sorteo-768-claro.png`
- **Qué está mal:** a 768 el contenido ocupa ~330 px centrados y el texto queda al tamaño de teléfono;
  no hay disposición en dos columnas (p. ej. ruleta + orden de cobro, formulario + resumen).
- **Regla/heurística:** 80.6, `frontend-responsive-layout`.
- **Corrección:** ancho máximo de contenido ~600 px a 768 y layout de dos columnas a ≥1024 en sorteo,
  detalle y crear grupo.

### UX-M-19 — Media — El detalle muestra «Grupo» como título aunque el servidor trae el nombre
- **Pantalla:** `/pasanaku/grupos/:id` entrando sin `?nombre=` (aviso, enlace, error, carga)
- **Captura:** `evidencia/grupo-formacion-390-claro.png`, `evidencia/grupo-error-390-claro.png`, `evidencia/grupo-carga-390-claro.png`
- **Qué está mal:** el título sale del query param `nombre`; si no viene, dice «Grupo» aunque
  `DetalleDelGrupo.nombre` llegó.
- **Regla/heurística:** orientación (Nielsen #1).
- **Corrección:** título = `detalle.nombre` cuando hay datos; el query param solo como valor provisional
  durante la carga.

### UX-M-20 — Media — Valores de catálogo crudos en pantalla
- **Pantalla:** `/pasanaku/grupos/:id`, lista de grupos
- **Captura:** `evidencia/simulado-grupo-botones-390-claro.png`
- **Qué está mal:** «estado», «Aporte de mon 4,44 · periodicidad»: cuando el valor no está en el mapa,
  se pinta tal cual (`textos_detalle_del_grupo.dart:16`, `_ => estado`). Además «Mis grupos» muestra
  «En proceso» para un grupo `EN_CURSO` mientras el detalle dice «En curso».
- **Regla/heurística:** 95.2.3 (nunca crudo), consistencia de vocabulario (`glosario-dominio`).
- **Corrección:** fallback humano («Estado no disponible») y registro del valor desconocido sin PII; un
  único mapa de estados compartido por lista y detalle.

### UX-M-21 — Media — Ruleta con nombres invertidos
- **Pantalla:** `/pasanaku/grupos/:id/sorteo`
- **Captura:** `evidencia/sorteo-390-claro.png`, `evidencia/sorteo-390-claro-s1.png`
- **Qué está mal:** las etiquetas de los gajos de la mitad inferior quedan cabeza abajo («oguH», «sènI»);
  ilegibles.
- **Regla/heurística:** legibilidad (`typography-systems`).
- **Corrección:** en `pintor_de_ruleta.dart`, rotar 180° la etiqueta cuando el ángulo del gajo está entre
  90° y 270°.

### UX-M-22 — Media — «Retenido Bs 150,00» sin explicación
- **Pantalla:** `/billetera/inicio`
- **Captura:** `evidencia/billetera-inicio-390-claro.png`
- **Qué está mal:** el saldo muestra «Retenido Bs 150,00» sin decir por qué está retenido, hasta cuándo
  ni si cuenta para pagar.
- **Regla/heurística:** claridad del dinero (`fintech-ux`), 91.3.4 (cada descuento explicado).
- **Corrección:** el chip abre una hoja inferior con el detalle («Bs 150 reservados para tu aporte del
  5/12 en Pasanaku de la oficina»).

### UX-M-23 — Baja — Ayuda que repite el placeholder en contraseña
- **Pantalla:** `/registro`, `/ingreso`
- **Captura:** `evidencia/alta-registro-390-claro-s1.png`
- **Qué está mal:** «Mínimo 8 caracteres» (placeholder) y debajo «Ocho caracteres o más».
- **Corrección:** dejar la regla solo en la ayuda; el placeholder vacío.

### UX-M-24 — Baja — Texto de custodia cortado detrás del pie fijo en el ingreso a 360
- **Pantalla:** `/ingreso`
- **Captura:** `evidencia/alta-ingreso-360-claro.png`
- **Qué está mal:** «Tu plata queda en una cuenta de custodia, separada del…» queda cortado bajo el pie.
- **Corrección:** margen inferior del scroll = alto del pie fijo.

### UX-M-25 — Baja — El avatar de «Tú» es un círculo vacío
- **Pantalla:** `/pasanaku/grupos/:id`
- **Captura:** `evidencia/grupo-curso-390-claro.png`
- **Qué está mal:** los demás integrantes tienen iniciales; el propio aparece vacío.
- **Corrección:** iniciales o foto de perfil con el mismo `AvatarDelIntegrante`.

### UX-M-26 — Baja — En web la URL no refleja la pantalla y el enlace directo se ignora
- **Pantalla:** portada → ingreso; apertura directa de `#/pasanaku/...`
- **Captura:** `evidencia/alta-ingreso-390-claro.png`; salida en `evidencia/salida-extra.txt`
- **Qué está mal:** tras tocar «Ya tengo cuenta» la URL sigue en `#/portada`; abrir directamente
  `#/pasanaku/mi-estado` con sesión termina en `#/billetera/inicio`. Solo afecta a la compilación web
  (no es el objetivo de la app), pero impide compartir/depurar enlaces.
- **Corrección:** usar `context.go`/`push` con `Router.optionURLReflectsImperativeAPIs` en web o
  aceptarlo como fuera de alcance y declararlo.

## Aviso posterior: el orden de cobro deja de ser por sorteo (orquestadora, 2026-12-01)

La orquestadora informó un cambio de regla de negocio: el orden de cobro pasa a decidirse por
**calificación crediticia**, no por sorteo. Por eso **UX-M-09 y UX-M-21 (pantallas de sorteo) quedan
superadas**: no hace falta corregirlas, esas pantallas se reemplazan. Los demás hallazgos siguen vigentes.
UX-M-07 (contraste de los chips «Turno N») sigue aplicando si los chips se conservan.

**Inventario de lo que menciona «sorteo» en el móvil** (`grep -rli sorteo`): rutas
`/pasanaku/grupos/:grupoId/sorteo`, `/pasanaku/sorteos/:sorteoId/verificar` y `/pasanaku/sorteos/:sorteoId/turno` ·
pantallas `pantalla_sorteo{,_orden,_vista}.dart`, `pantalla_verificar_sorteo.dart`, `pantalla_turno.dart`,
`ruleta_del_sorteo.dart`, `pintor_de_ruleta.dart`, `marco_de_ruleta.dart`, `orquesta_del_sorteo.dart`,
`anuncio_del_sorteo.dart`, `orden_de_cobro.dart`, y dentro de `pantalla_del_grupo.dart`,
`seccion_del_grupo.dart`, `pantalla_crear_grupo.dart`/`opciones_de_grupo.dart` (opción «Sorteo al azar»),
`abrir_mi_grupo.dart`, `laminas_del_tour.dart` · dominio `cu60_sortear_turnos.dart`,
`cu61_verificar_sorteo.dart`, `detalle_del_grupo.dart` · textos `pasanaku/textos_detalle_del_grupo.dart` (12),
`pasanaku/textos.dart` (4), `pasanaku/textos_de_verificacion_del_grupo.dart` (4),
`pasanaku/textos_de_refirma_y_etapa.dart` (2), `pasanaku/textos_del_traspaso.dart` (1),
`identidad/textos.dart` (1), `identidad/textos_del_alta.dart` (1) · diseño `organismos/panel_sorteo.dart`,
`ilustraciones/arte_sorteo_a_la_vista.dart`, `catalogo/muestras.dart`; además el contrato `grupos.yaml`
(`SorteoDelDetalle`, `puedeSortear`, `modalidadTurnos`).

## Lo que está bien (no tocar)
- Envío doble bloqueado en crear grupo: spinner en el botón y **1 solo `POST /grupos`** tras dos toques.
- Estado vacío de «Tus grupos» orienta («Unite con el QR… u organizá uno») con dos acciones.
- Error 503 del detalle: mensaje humano + referencia + «Volver a intentar», en claro y oscuro
  (`evidencia/grupo-error-390-claro.png`, `evidencia/grupo-error-390-oscuro.png`); carga con esqueleto (`evidencia/grupo-carga-390-claro.png`).
- Recarga explica que «El saldo no cambia al instante» (91.3.1) y crear grupo calcula «Vas a enviar…
  cada turno junta…».
- `pantalla_sorteo.dart` respeta `disableAnimations` (movimiento reducido).
- Sin literales de color/tipografía en `apps/movil/lib` (`grep Color(0x|fontSize: [0-9]` = 0); 2
  `EdgeInsets` con números sueltos (`soporte/boton_segun_capacidad.dart:51`,
  `soporte/capa_de_aviso_de_contrato.dart:25`), fuera del ciclo central.
- Consola sin errores nuevos en todas las pantallas (solo el 404 de `GET /version`, que el simulado no
  publica, y los 422/503 provocados a propósito).

## No cubierto
- Dispositivo real Android/iOS, TalkBack/VoiceOver (solo árbol de semántica de Flutter web).
- KYC con cámara, prueba de vida y subida de carnet (plugins nativos; en web no se ejercitan).
- Recarga completa hasta QR/acreditación y retiro; MFA con código erróneo; sesión vencida; sin conexión.
- «Cobrar mi turno» (lo construye EJEC-3).
- Estados con el backend real: todo lo de arriba es contra el simulado y un doble sintético.
