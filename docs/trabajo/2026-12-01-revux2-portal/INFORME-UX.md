# INFORME UX — Portal admin (backoffice), ciclo central · REVUX-2

> **Totales: 34 hallazgos — Bloqueante 2 · Alta 8 · Media 15 · Baja 9.**
> Destino: sesión EJEC-4 (entrega: autorizar/ejecutar/desembolso + invitación de operador) y orquestadora.

- Fecha: 2026-12-01 · Base: `dev` @ `da44e755` · Rama: `claude/mvp-revux2-portal`
- Entorno: `ng serve` (Angular 22) + mock Prism del contrato (`@aportaya/simulado`, :4010) por `proxy.e2e.json`.
  Sesión con el **doble** de `e2e/apoyo/sesion-e2e.ts` (pantalla de ingreso real; token con forma JWT, sin firma)
  y permisos de administrador de plataforma + tesorería + cumplimiento. Chromium headless, un navegador a la vez.
- Viewports: 390×844, 768×900, 1440×900 · temas claro y oscuro (`prefers-color-scheme`).
- Estados: con datos (mock), **vacío** y **error 503** simulados con `page.route` (doble de red, regla 65).
- Evidencia: 145 capturas en `evidencia/`. Nombre: `<pantalla>[-detalle][-vacio|-error]-<ancho>-<claro|oscuro>.png`.

## Lo que está bien (no tocar)

- **axe-core WCAG 2.0/2.1/2.2 A+AA: 0 violaciones** en las 15 rutas del alcance, claro y oscuro (`evidencia/axe-y-chequeos.json`).
- **Modo oscuro coherente** en todas las pantallas revisadas; tokens del sistema, sin colores rotos.
- **Error accionable, nunca crudo**: con un 503 cuyo `detail` era `upstream connect error…`, ninguna pantalla mostró ese texto; todas
  muestran "Probá de nuevo en unos minutos", código de seguimiento y botón de reintento (`*-error-*.png`).
- **Sin desborde horizontal de página** en 390 ni 768 en ninguna ruta; las tablas colapsan a tarjetas en 390 sin perder la acción.
- **Consola y red limpias**: 0 errores de consola y 0 respuestas 4xx/5xx inesperadas en el barrido con datos (`log-normal.json`).
- Separación de funciones **dicha** en Retiros ("quien pidió un retiro no lo decide") y Cierres ("Cerrar un día es de Contabilidad").
- Retiro: idempotencia por contenido y estado "sin confirmar" que conserva lo escrito (`pantalla-de-aprobacion-de-retiro.ts:136-180`).
- Custodia y Cierres tienen paso de revisión/confirmación antes de registrar.

---

## Bloqueantes

### UX-P-01 — Aprobar un retiro sin ver qué se aprueba, sin confirmación ni step-up
- **Severidad:** Bloqueante · **Pantalla:** `/operacion/retiros/:ordenId`
- **Captura:** `evidencia/retiros-detalle-1440-claro.png`, `evidencia/retiros-detalle-390-oscuro.png`, `evidencia/retiros-1440-claro.png`
- **Qué está mal:**
  1. La pantalla de decisión solo muestra Pedido / Costo / Neto. No muestra **quién pidió**, **a qué cuenta va** (titular, banco,
     verificada o no, fecha del último cambio de cuenta), **cuándo se pidió**, **enfriamiento** ni **segundo factor** — todo eso
     existe en la bandeja pero no llega al detalle.
  2. El resumen de montos sale **solo del estado de navegación** (`this.router.currentNavigation()?.extras.state?.['retiro']`,
     `pantalla-de-aprobacion-de-retiro.ts:119`). Por enlace directo, recarga o aviso, la persona decide **sin ver ni el monto**.
  3. "Autorizar el retiro" se registra con un clic: **sin diálogo de confirmación con el resumen y sin step-up** (el step-up existe
     solo en `rutas/sistemas/dominio/paso-de-seguridad.ts`).
- **Regla:** 91.3.3 (desembolso contra cuenta verificada y enfriamiento), criterio del encargo "confirmaciones y step-up donde se
  mueve dinero", `money-movement-safety`, `fintech-ux`, 95.2 (estados del dato que se decide).
- **Corrección:** cargar la orden por `ordenId` desde el servidor (GET del retiro) y no depender del `state`; tarjeta de contexto
  con solicitante, cuenta destino enmascarada + estado de verificación + fecha de cambio, fecha, enfriamiento, segundo factor;
  al elegir "Autorizar", modal (`role="alertdialog"`, foco inicial en "Cancelar", Escape, restauración del foco) con monto neto y
  cuenta destino, y step-up reutilizando `paso-de-seguridad.ts`. **Aplica igual a la autorización/ejecución de entregas que
  construye EJEC-4.**

### UX-P-02 — Cierres diarios muestran importes "sin moneda" (el contrato no la trae)
- **Severidad:** Bloqueante · **Pantalla:** `/operacion/cierres-diarios`
- **Captura:** `evidencia/cierres-1440-claro.png`, `evidencia/cierres-390-claro.png`
- **Qué está mal:** Recaudado / Conciliado / Excepciones se ven como `4,44 · sin moneda`. La UI es honesta, pero el contrato
  `servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml:1344` declara `totalRecaudado … description: Sin
  moneda (A-7)`. Un importe sin moneda está **prohibido** (91.1.2) y en una plataforma con BOB y USD (ver formulario de custodia)
  el cierre es ambiguo. `aportes.yaml:638` sí la trae: la información existe aguas arriba.
- **Regla:** 91.1.2, 96.4.
- **Corrección:** agregar `moneda` (ISO-4217) al esquema del cierre en `nucleo-financiero` (cambio compatible: campo nuevo),
  y en la UI usar `ap-monto` con moneda como en Custodia. Si un día tiene dos monedas, una fila por moneda.

---

## Alta

### UX-P-03 — El tablero no dice qué tiene pendiente la persona del ciclo central
- **Severidad:** Alta · **Pantalla:** `/tablero`
- **Captura:** `evidencia/tablero-1440-claro.png`, `evidencia/tablero-390-claro.png`, `evidencia/tablero-vacio-1440-claro.png`
- **Qué está mal:** "Requiere tu acción" tiene 5 bandejas (`rutas/tablero/dominio/bandejas.ts:40-78`: retiros, reclamos, alertas,
  casos, desembolsos con excepción). **Faltan las colas del ciclo central**: verificaciones de identidad por decidir, admisiones
  a grupos, postulaciones a organizador (y, cuando existan, entregas por autorizar / por ejecutar). Además solo dice "Hay
  pendientes", sin **cantidad ni antigüedad** del más viejo ("la cantidad la ves en la bandeja"): no se puede priorizar.
  Cada tarjeta repite "Consultada 1 dic 2026, 19:51 (La Paz)".
- **Regla:** criterio 1 del encargo, `dashboard-data-ui`, `frontend-navigation-ia`.
- **Corrección:** sumar a `bandejas.ts` las bandejas de `/cumplimiento/verificaciones?estado=por-decidir`, `/admisiones?estado=PENDIENTE`,
  `/postulaciones-organizador?estado=PENDIENTE` y las de entrega de EJEC-4; mostrar "N pendientes · la más antigua hace X";
  ordenar las tarjetas por antigüedad; un solo "Consultado a las 19:51" en la cabecera de la sección.

### UX-P-04 — Postulaciones a organizador: la persona es un UUID
- **Severidad:** Alta · **Pantalla:** `/postulaciones-organizador` (+detalle)
- **Captura:** `evidencia/postulaciones-1440-claro.png`, `evidencia/postulaciones-detalle-1440-claro.png`, `evidencia/postulaciones-390-oscuro.png`
- **Qué está mal:** la lista identifica cada postulación por `c0e3e83e…` y el detalle por "Persona que postuló:
  2a5bcbc6-4d81-…". No hay nombre, ni estado de verificación de identidad, ni enlace a la ficha del participante
  (`/cumplimiento/participantes/:usuarioId` existe). Se pide aprobar a alguien que no se puede reconocer.
- **Regla:** `web-backoffice` (decidir con contexto), `ux-clarity-usability`, 96.5.3 (respuesta por vista: la vista sí necesita el nombre).
- **Corrección:** columna "Persona" con nombre y estado KYC (chip), enlace a la ficha de participante; el UUID pasa a dato
  secundario copiable. Si el contrato no trae nombre, pedirlo al servicio dueño (no componerlo en el front).

### UX-P-05 — Admisión: el detalle no dice a quién ni a qué grupo se admite
- **Severidad:** Alta · **Pantalla:** `/admisiones/:solicitudId`
- **Captura:** `evidencia/admisiones-detalle-1440-claro.png`, `evidencia/admisiones-1440-claro.png`
- **Qué está mal:** el detalle muestra solo "Evidencia del algoritmo" y el historial de decisiones; **no** muestra postulante,
  grupo, cupos pedidos, puntaje ni estado (la lista sí: "Ana Rojas (ejemplo) · PASA-0001 · 1 cupo · 0,82"). Además la escala no
  coincide: lista "Puntaje 0,82" vs detalle "Reputación 82/100". Con el mock, la lista dice **Pendiente** y el detalle "La
  solicitud ya está resuelta" (fixtures distintos, pero la pantalla no muestra estado en la cabecera para que se note).
- **Regla:** `web-backoffice`, `ux-clarity-usability`, `dashboard-data-ui` (una escala por métrica).
- **Corrección:** cabecera del detalle con postulante (enlace a participante), grupo (enlace a `/grupos/:id`), cupos, puntaje en la
  misma escala que la lista y chip de estado; el formulario de resolución debajo.

### UX-P-06 — Desembolsos: bandeja sin acción, sin beneficiario y sin cola "por hacer"
- **Severidad:** Alta · **Pantalla:** `/operacion/desembolsos` — **para EJEC-4**
- **Captura:** `evidencia/desembolsos-1440-claro.png`, `evidencia/desembolsos-768-oscuro.png`, `evidencia/desembolsos-vacio-1440-claro.png`
- **Qué está mal:** ninguna fila tiene acción (ni "Ver", ni "Reintentar", ni "Autorizar"); no hay columna de **beneficiario,
  grupo ni turno**; "Entrega" es un UUID truncado (`c2d6e0bb…`) sin enlace; el filtro por defecto es "Las excepciones", así que la
  operación normal (entregas por autorizar / por ejecutar) no tiene dónde verse. En 768 la columna "Entrega" queda fuera de vista.
- **Regla:** criterio 1 y "separación de funciones visible" del encargo, `frontend-data-tables`, 91.3.
- **Corrección (insumo para EJEC-4):** pestañas o filtro por estado con "Por autorizar" y "Por ejecutar" como entradas por defecto
  según el permiso; columnas Grupo · Turno · Beneficiario (cuenta enmascarada + verificada) · Neto con moneda · Estado ·
  Acción; acción por fila según permiso y **mostrar quién autorizó** cuando la persona va a ejecutar ("Autorizó: X · vos no
  podés ejecutar lo que autorizaste" si es la misma); detalle con las líneas de deducción (91.3.4). Confirmación + step-up como en UX-P-01.

### UX-P-07 — Custodia: "Descuadre Bs 4,44" y "Cuadrada" en la misma fila
- **Severidad:** Alta · **Pantalla:** `/operacion/custodia`
- **Captura:** `evidencia/custodia-1440-claro.png`, `evidencia/custodia-390-claro.png`, `evidencia/custodia-1440-oscuro.png`
- **Qué está mal:** la columna Diferencia pinta "⚠ Descuadre Bs 4,44" (rojo) mientras Estado dice "Cuadrada" (verde) y
  "Descuadres abiertos 0". Los datos son del mock, pero la pantalla deriva el rojo de la diferencia y el verde del estado sin
  reconciliarlos: dos fuentes para el mismo juicio (91.1.5). Con dato real contradictorio, la persona no sabe a cuál creer.
- **Regla:** 91.1.5, `dashboard-data-ui`.
- **Corrección:** el juicio (cuadrada/descuadre) sale de **un** campo del servidor; si la diferencia ≠ 0 y el estado es "Cuadrada",
  mostrar un aviso explícito "Inconsistencia: reportar" en vez de dos chips opuestos.

### UX-P-08 — Registrar conciliación pide un UUID que la tabla muestra truncado
- **Severidad:** Alta · **Pantalla:** `/operacion/custodia` → "Registrar conciliación"
- **Captura:** `evidencia/custodia-registrar-1440-claro.png`, `evidencia/custodia-1440-claro.png`
- **Qué está mal:** el primer campo es "Identificador de la cuenta de custodia" en **texto libre**, con la ayuda "Lo ves en la
  columna de cada conciliación anterior": en escritorio esa columna lo muestra truncado (`66d81a5c…`). Se fuerza a copiar un UUID a
  mano en un formulario que mueve el encaje.
- **Regla:** `frontend-forms-ux` (no pedir lo que el sistema ya sabe), 95.3.
- **Corrección:** selector de cuentas de custodia (alias + banco + moneda, que además fija la moneda y elimina el radio BOB/USD).

### UX-P-09 — El detalle de grupo no muestra el ciclo
- **Severidad:** Alta · **Pantalla:** `/grupos/:grupoId`
- **Captura:** `evidencia/grupos-detalle-1440-claro.png`, `evidencia/grupos-detalle-390-claro.png`
- **Qué está mal:** solo datos estáticos (código, estado, aporte, periodicidad, cupos, inicio) y la lista de cupos. No hay
  **turno actual, próximo beneficiario, aportes del período por cupo (pagado / pendiente / en mora), entregas hechas** ni enlace a
  la entrega/desembolso del turno. Es la pantalla donde la persona operadora sigue el ciclo central y hoy no lo muestra.
- **Regla:** criterio 1 del encargo, `rosca-group-lifecycle`, `dashboard-data-ui`.
- **Corrección:** bloque "Ciclo" (turno N de M, beneficiario, fecha de entrega, estado de la entrega con enlace a desembolsos) y
  columna por cupo con el estado del aporte del período. Leer de los servicios dueños, no sumar pagos en el front (91.1.5).

### UX-P-10 — Pestañas de postulaciones se cortan en móvil sin indicación
- **Severidad:** Alta · **Pantalla:** `/postulaciones-organizador` @390
- **Captura:** `evidencia/postulaciones-390-oscuro.png`, `evidencia/postulaciones-390-claro.png`
- **Qué está mal:** el control segmentado (Todas · Pendiente · En revisión · Aprobada · Rechazada) desborda: "Apr…" cortado y
  "Rechazada" invisible, sin sombra ni flecha. En móvil **no se puede filtrar por Rechazada** sin descubrir el desplazamiento.
- **Regla:** 95.4.4, `frontend-responsive-layout`.
- **Corrección:** en < 600 px usar el mismo `select` etiquetado "Estado" que Verificaciones/Admisiones (componente existente),
  o envolver las pestañas.

---

## Media

### UX-P-11 — Campos que contradicen el estado del expediente
- **Pantallas:** verificación (detalle), postulación (detalle), desembolsos · **Captura:** `verificaciones-detalle-1440-claro.png`,
  `postulaciones-detalle-1440-claro.png`, `desembolsos-1440-claro.png`
- **Qué está mal:** expediente "Pendiente" muestra "Resuelto 15 ene 2026" y "Motivo del rechazo: motivoRechazo"; postulación
  "Pendiente" muestra "Resuelta el" y "Motivo del rechazo"; desembolso "Creada" con "Último resultado: Exitoso". (Datos del mock;
  la plantilla los pinta sin condicionar al estado.)
- **Regla:** `frontend-ux-states`, `state-machines-workflows`. **Corrección:** mostrar Resuelto/Motivo solo en estados terminales;
  en pendiente, "Sin resolver todavía".

### UX-P-12 — Lista de verificaciones: "Tardó menos de un minuto" en un pendiente
- **Captura:** `verificaciones-1440-claro.png` · **Qué está mal:** para un expediente sin decidir la columna debería decir cuánto
  **lleva esperando**, no cuánto tardó. **Corrección:** "Esperando hace X" si no está resuelto; "Tardó X" si sí. Ordenar por espera.

### UX-P-13 — Verificación: la decisión vive escondida en una pestaña
- **Captura:** `verificaciones-detalle-1440-claro.png`, `verificaciones-detalle-decision-1440-claro.png`
- **Qué está mal:** la vista abre en "Resumen" sin CTA; la acción está en la 3.ª pestaña "Decisión pendiente". Los botones
  Aprobar/Rechazar aparecen deshabilitados (Aprobar por fotos faltantes, Rechazar por motivo vacío) sin que el botón diga por qué.
- **Regla:** `web-backoffice`, 95.3. **Corrección:** panel de decisión fijo a la derecha (o debajo en móvil) visible desde el
  Resumen; Rechazar habilitado que, al pulsar sin motivo, marque el campo con error (en vez de deshabilitar).

### UX-P-14 — Fechas en cuatro formatos
- **Captura:** `postulaciones-detalle-1440-claro.png` (`2026-01-15`, `15/01/2026 06:30`), `admisiones-detalle-1440-claro.png`
  (`08/10/2026 10:20`), `verificaciones-1440-claro.png` (`15 ene 2026`), `desembolsos-1440-claro.png` (`15 ene 2026, 06:30 (La Paz)`)
- **Regla:** `ux-writing-microcopy`, `frontend-i18n-l10n`. **Corrección:** un solo formateador (`fechaComoSeVe` de
  `operacion/comun/como-se-ve.ts`) para todo el portal: fecha "15 ene 2026", fecha-hora "15 ene 2026, 06:30 (La Paz)".

### UX-P-15 — Historial de decisiones con verbos en vez de resultados
- **Captura:** `postulaciones-detalle-1440-claro.png` ("Aprobar"), `admisiones-detalle-1440-claro.png` ("Aceptar")
- **Corrección:** chips en participio: "Aprobada", "Aceptada", "Rechazada".

### UX-P-16 — Nombres distintos para lo mismo
- **Captura:** `admisiones-1440-claro.png`, `tablero-1440-claro.png`, `verificaciones-*`
- **Qué está mal:** menú "Admisiones a grupos" · título "Solicitudes de ingreso a grupos" · tarjeta del tablero "Solicitudes de
  ingreso" · grupo de menú "Grupos y admisiones". Estado "Por decidir" (filtro) · "Pendiente" (chip) · "Decisión pendiente"
  (pestaña). Las migas dicen "Operación > Postulación a organizador" sin el nivel "Grupos y admisiones" ni enlace a la lista.
- **Regla:** `ux-writing-microcopy`, `frontend-navigation-ia`. **Corrección:** glosario único (título = texto del menú) y migas con
  todos los niveles enlazados.

### UX-P-17 — Bandejas que abren en "Todas" en vez de lo pendiente
- **Captura:** `postulaciones-1440-claro.png`, `admisiones-1440-claro.png` · **Qué está mal:** Verificaciones abre en "Por decidir";
  Postulaciones y Admisiones abren en "Todas". **Corrección:** abrir en "Pendiente" y recordar el filtro en la URL.

### UX-P-18 — Paginación inconsistente y ausente
- **Captura:** `postulaciones-1440-claro.png` ("Primeras / Siguientes", sin número de página, "Siguientes" activo con 1 fila),
  `grupos-1440-claro.png` (sin controles) · **Qué está mal:** `listado-de-grupos.ts` no pasa paginación a `ap-tabla-de-datos`
  (regla 96.6.1: todo listado paginado). **Corrección:** usar la paginación de `ap-tabla-de-datos` como en Admisiones/Custodia
  ("Página X de Y · Filas por página · Anterior/Siguiente") en las tres.

### UX-P-19 — Vacíos mudos o equivocados
- **Captura:** `postulaciones-vacio-1440-claro.png`, `grupos-vacio-1440-claro.png`, `admisiones-vacio-1440-claro.png`
- **Qué está mal:** con filtro "Todas"/"Todos" dicen "No hay postulaciones **con este estado**" y "No hay grupos con este estado";
  Admisiones dice "No hay solicitudes de ingreso" sin orientar. (Verificaciones, Custodia, Cierres, Desembolsos y Retiros sí
  orientan: usarlos de modelo.) Todos usan el ícono de lupa.
- **Regla:** 95.2.2. **Corrección:** texto según filtro ("Todavía no hay postulaciones. Llegan cuando alguien pide organizar
  desde la app.") e ícono del dominio.

### UX-P-20 — El foco no va al primer error al enviar
- **Captura:** `postulaciones-detalle-validacion-1440-claro.png`, `ingreso-error-credenciales-1440-claro.png`
- **Qué está mal:** tras enviar con errores el foco queda en el botón (`axe-y-chequeos.json → extra.postFoco`, `loginErrorFoco`).
  Los mensajes están bien asociados, pero quien usa teclado o lector no llega a ellos.
- **Regla:** 95.3.1, WCAG 3.3.1, `frontend-forms-ux`. **Corrección:** enfocar el primer control inválido al fallar la validación.

### UX-P-21 — Motivo opcional al rechazar un retiro
- **Captura:** `retiros-detalle-1440-claro.png` · **Qué está mal:** "Motivo (opcional)" aunque la ayuda dice "Al rechazar, explicá
  por qué: la persona lo va a necesitar". Verificación y postulación lo exigen. **Regla:** 91.4, coherencia de formularios.
  **Corrección:** obligatorio si el desenlace es "Rechazar" (validación en cliente y servidor).

### UX-P-22 — Tabla de desembolsos a 768 esconde la columna de enlace
- **Captura:** `desembolsos-768-oscuro.png`, `desembolsos-768-claro.png` · **Corrección:** a < 1024 px pasar a tarjetas (como a 390)
  o fijar la primera y la última columna; sombra visible de desplazamiento.

### UX-P-23 — Cobertura sin formato: "4.444444"
- **Captura:** `custodia-1440-claro.png` · **Qué está mal:** punto decimal y 6 decimales en un portal que usa coma.
  **Corrección:** formatear como razón o porcentaje con el formateador común ("444,4 %" o "4,44×") y explicar el umbral del encaje.

### UX-P-24 — Tablero financiero: 16 tarjetas idénticas "Sin datos"
- **Captura:** `tablero-financiero-1440-claro.png` · **Qué está mal:** cada tarjeta repite "No hubo operaciones que medir, o el
  servicio dueño todavía no lo publicó": no distingue **cero** de **no publicado**. "Algún indicador de este período es
  provisorio" no dice cuál.
- **Regla:** `dashboard-data-ui`, 95.2. **Corrección:** distinguir "0 (sin operaciones)" de "Sin publicar por <servicio>"; un aviso
  único de sección cuando todas están vacías; marcar con chip "Provisorio" la tarjeta concreta.

### UX-P-25 — Buscador de verificaciones sin etiqueta visible y con placeholder cortado
- **Captura:** `verificaciones-1440-claro.png`, `verificaciones-390-claro.png` · **Qué está mal:** "Buscar por nombre, teléfono,
  correo, documento o…" se corta; los otros filtros tienen etiqueta visible y este no. **Regla:** 95.3.5. **Corrección:**
  etiqueta "Buscar" + ayuda corta debajo ("Nombre, teléfono, correo o documento").

---

## Baja

### UX-P-26 — Tablero en error: cuatro bloques de error con códigos largos
- **Captura:** `tablero-error-1440-claro.png` · **Corrección:** un aviso único con un código y "Reintentar todo"; unificar verbo de
  reintento ("Reintentar" / "Volver a intentar" / "Actualizar" hoy conviven).

### UX-P-27 — Retiro: campo de identificador deshabilitado con ayuda de formato UUID
- **Captura:** `retiros-detalle-1440-claro.png` · **Corrección:** con `ordenId` en la ruta, mostrar el identificador como dato
  copiable, no como campo deshabilitado con "Tiene la forma 8-4-4-4-12".

### UX-P-28 — Valores de enumerado desconocidos se pintan crudos
- **Captura:** `grupos-1440-claro.png`, `grupos-detalle-1440-claro.png` ("estado", "estadoParticipante") · **Corrección:** fallback
  "Estado desconocido (<código>)" en el mapeo de etiquetas.

### UX-P-29 — Código interno "CU-02" visible en móvil
- **Captura:** `verificaciones-390-claro.png` ("CUMPLIMIENTO · CU-02") · **Corrección:** quitar el código del caso de uso de la cabecera.

### UX-P-30 — Admisiones: "Abrir una solicitud por identificador" ocupa el lugar principal
- **Captura:** `admisiones-1440-claro.png` · **Corrección:** moverlo a un enlace secundario ("¿Tenés el identificador del aviso?");
  la bandeja primero. El buscador ya cubre el caso.

### UX-P-31 — Selectores nativos de fecha/mes siguen el idioma del sistema
- **Captura:** `tablero-financiero-1440-claro.png` ("November 2026"), `custodia-registrar-1440-claro.png` ("mm/dd/yyyy"),
  `locale-es-BO-inputs-nativos.png` · **Nota:** dependiente del entorno (Chromium headless ignora `locale`); en un navegador en
  español se verá en español. **Corrección:** mostrar la fecha elegida formateada al lado ("noviembre de 2026").

### UX-P-32 — Objetivos táctiles chicos en enlaces de identificador
- **Captura:** `postulaciones-390-claro.png`, `admisiones-390-claro.png`, `grupos-390-claro.png` · **Qué está mal:** 56×19 y 38×19
  px (`axe-y-chequeos.json → desborde`). axe no lo marca por separación, pero en móvil cuesta. **Corrección:** altura mínima 24 px (WCAG 2.5.8).

### UX-P-33 — Detalle de admisión con márgenes distintos al resto
- **Captura:** `admisiones-detalle-1440-claro.png` (contenido empieza en x≈336 vs 280 en las demás) · **Corrección:** usar el
  mismo contenedor de página.

### UX-P-34 — Ingreso: saludo con género
- **Captura:** `ingreso-1440-claro.png` ("Bienvenido de vuelta") · **Corrección:** "Te damos la bienvenida" o "Hola de nuevo".

---

## No cubierto
- **Datos reales**: todo contra el mock de Prism (un ejemplo fijo por endpoint). Paginación con muchas filas, textos largos y
  montos grandes no se ejercitaron.
- **Stack local** (servicios Java + Postgres) no levantado: no hay persistencia ni respuestas 4xx/409 reales.
- **Envío real de decisiones**: se ejercitó validación de postulación; no se registró ninguna decisión contra servidor.
- **Lector de pantalla** real y recorrido completo por teclado: solo axe + chequeo de foco puntual.
- **Pantallas de EJEC-4** (autorizar/ejecutar entrega, invitación de operador): no existen en `dev`; sus requisitos están en UX-P-01 y UX-P-06.
- Estado **sin conexión** y **sin permiso** por pantalla: no se capturaron.
