---
tags:
  - producto
  - frontend
  - flujo
  - pantallas
  - backoffice
titulo: "Flujo de pantallas · backoffice administrador"
fecha: 2026-08-19
alcance: apps/backoffice (Angular) · el recorrido de [[Flujo funcional · usuario administrador]] pantalla por pantalla
---

# Flujo de pantallas · backoffice administrador

> ⛔ **Antes de implementar algo de este documento, leé y obedecé
> [[Contrato de implementación para IA]].** No inventes rutas, organismos, endpoints, permisos
> ni campos: solo existe lo listado acá o en una fuente de verdad; lo demás es **hueco**. Cada
> ruta se monta según el permiso del token (default-deny); el CRUD "borra" con soft delete.

> **Qué es este documento.** El recorrido de [[Flujo funcional · usuario administrador]]
> traducido a **pantallas concretas** de `apps/backoffice` (Angular, carga perezosa por
> dominio, `httpResource`). Espejo, del lado de operación, de
> [[Flujo de pantallas · app del participante]]. Cada pantalla dice su ruta, qué organismos de
> `packages/ui` compone, sus estados, el **permiso** que la habilita, el AF/CU que sirve, el
> endpoint del gateway y **qué carril** la construye (`docs/planes/16 · Carriles de frontend`).
>
> **Stack.** Front = **monorepo yarn workspaces orquestado con Turborepo**. El backoffice es
> **Angular** (*standalone*, *zoneless*, señales) con **un enchufe de rutas por dominio** (una
> ruta = un componente en `rutas/<dominio>/`, registrado en el `<dominio>.routes.ts` de ese
> dominio; el shell no se toca) y `httpResource` para el estado de servidor —
> [[ADR-044 Frontend en Angular y Flutter]]. Va **detrás de login y `noindex`**. Habla con
> los microservicios **Spring Boot** por el gateway, vía el cliente generado
> `clientes/angular`. **El mapa pantalla por pantalla, con su ruta Angular y el delta de la
> maqueta que la fija, está en `docs/planes/22 Mapa de la maqueta · pantalla, carril y mundo.md` §3.**

## 0 · Reglas que valen para toda pantalla del backoffice

1. **Pantallas densas, no la app estirada** ([[ADR-044 Frontend en Angular y Flutter]]): escritorio, tablas
   grandes, filtros y exportación. El organismo de trabajo es **`TablaDeDatos`** (toolbar con
   búsqueda y filtros, orden por columna, selección múltiple, paginación y **virtualización**).
2. **Los cuatro estados, siempre**: cargando (esqueleto) · vacío · error (con `sinConexion`) ·
   con datos. Ninguna tabla sin sus cuatro estados.
3. **El permiso manda la ruta.** Cada ruta declara el permiso que exige; sin él, no se monta y
   no aparece en la navegación. El guard de la API **niega por omisión** — la UI solo refleja
   lo que el token ya permite ([[ADR-024 Autenticación y sesión distribuida]]).
4. **Segregación en pantalla.** Cuando una acción exige doble control (autorizar vs ejecutar),
   la pantalla del segundo rol muestra lo que el primero dejó **listo para** su paso, nunca el
   botón del otro lado. Un mismo operador no ve los dos botones.
5. **Todo deja rastro.** Cada acción con efecto pide **motivo** y queda en la bitácora; las
   pantallas de decisión que perjudican a alguien siguen el patrón de **debido proceso**
   (causal → notificación → descargo → decisión motivada → apelación por otro).
6. **Cada pantalla declara para qué sirve, en lenguaje de negocio.** Arriba de todo, antes del
   título, una línea corta que responde **qué problema resuelve y qué pasa si no existe** —«prueba
   todos los días que el dinero que dicen los libros existe de verdad en el banco»—, no qué hace
   técnicamente. Sirve para tres cosas: que un operador nuevo entienda su pantalla sin manual,
   que en una inspección se pueda explicar el control sin traducir, y que nadie construya una
   pantalla cuyo propósito no sepa escribir en una frase. Si no se puede escribir esa línea, la
   pantalla no debería existir.
7. **CRUD completo, con el ciclo de vida del dominio.** Cada recurso administrable expone las
   cuatro operaciones — **todo lo que deba poder borrarse, se puede** — pero en un sistema con
   dinero el "borrar" es casi siempre **soft delete**, no un `DELETE` físico (§8):
   - **Crear** = `POST` (alta).
   - **Leer** = `GET` colección (con búsqueda, filtros y paginación en `TablaDeDatos`) + `GET /{id}` (detalle).
   - **Actualizar** = `PUT`/`PATCH` para datos editables; para **catálogo regulado**
     (tarifario, políticas, plantillas, umbrales) editar es **publicar una vigencia nueva**
     (versionado), nunca pisar la vigente.
   - **Borrar = _soft delete_**: baja lógica (estado + fecha) vía `POST /{id}/baja` o `DELETE`
     que **desactiva** conservando el historial; el registro no desaparece, deja de estar
     activo. La **única excepción es lo financiero**: libro, asientos, movimientos, eventos y
     bitácora son **append-only** y no se borran ni con soft delete — se corrigen con el
     **movimiento inverso**.

## 1 · Mapa de navegación

```mermaid
flowchart TD
    L["acceso/ingreso<br/>credencial"] --> SF["acceso/desafio<br/>TOTP, siempre"]
    SF --> SH
    L -.-> RCP["acceso/recuperacion"]
    RCP --> APB["acceso/aprobaciones<br/>otra identidad aprueba"]
    APB --> L
    SF -.-> RIF["acceso/reinscripcion-factor<br/>cuatro ojos + enfriamiento"]
    RIF --> APB
    subgraph SH["Shell backoffice — carril B (F6)"]
      NAV["Navegación lateral por rol"]
      TAB["Tablero de indicadores"]
    end
    TAB --> OP["Operación — B1 (F7)"]
    TAB --> CU["Cumplimiento — B2 (F8)"]
    TAB --> CT["Contabilidad/ERP — B3 (F13)"]
    TAB --> PU["Publicidad — B4 (F14)"]

    subgraph OP["Operación · rutas/operacion/"]
      CONC["Conciliación custodia/encaje"]
      CIER["Cierre diario"]
      DES["Desembolsos (autorizar/ejecutar)"]
      REC["Reclamos"]
      ROL["Roles y accesos"]
      TAR["Tarifario"]
      REP["Reportes / exportación"]
    end
    subgraph CU["Cumplimiento · rutas/cumplimiento/"]
      ALE["Alertas de monitoreo"]
      CASO["Casos / ROS"]
      UIF["Reportes UIF"]
      RIE["Riesgo y seguridad"]
      GOB["Comité de gobierno"]
    end
    subgraph CT["Contabilidad · rutas/contabilidad/"]
      PER["Período"]
      PRES["Presupuesto"]
      CXP["Compras y CxP"]
      ACT["Activos"]
      EEFF["Estados financieros"]
    end
    subgraph PU["Publicidad · rutas/publicidad/"]
      ANU["Anunciantes"]
      CAMP["Campañas (aprobar)"]
      MOD["Moderación creativa"]
      LIQ["Liquidación"]
    end
    classDef seg fill:#fde,stroke:#a05;
    class DES,CXP,CAMP,RCP,APB,RIF seg;
```

> Los bloques rosados exigen **doble control**: la pantalla nunca muestra los dos lados al mismo
> operador.

---

## 2.0 · Acceso · carril **B** (F6) · `apps/backoffice/src/app/rutas/acceso/`

> Las únicas rutas **públicas** del backoffice. Todo lo demás exige token con permiso; estas
> exigen lo contrario: **no** se montan con sesión viva. Implementan
> [[CU-04 Autenticar con MFA y registrar dispositivo]] y
> [[CU-09 Cambiar credenciales y solicitar la baja]] §8–§9 bajo
> [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]].

### 2.0.1 · `acceso/ingreso` — Credencial (AF-01)
- **Organismos:** `FormularioAcceso` (moléculas `CampoTexto`, `CampoClave`, `BotonPrimario`,
  `AvisoError`). **Sin** «recordar este equipo» y **sin** atajo biométrico: no existen en esta
  pantalla, no están ocultos.
- **Estados:** cargando · error (`sinConexion` incluido) · bloqueado (con el tiempo restante) ·
  éxito → `acceso/desafio`.
- **Mensajes:** el error **no distingue** si el usuario existe. Uno solo:
  `CREDENCIAL_INVALIDA`.
- **Endpoint:** `POST /sesiones` (paso 1). **Permiso:** ruta pública.

### 2.0.2 · `acceso/desafio` — Segundo factor (AF-01)
- **Organismos:** `DesafioSegundoFactor` (molécula `CampoCodigo` de seis dígitos, cuenta regresiva
  de vigencia, enlace «usar un código de respaldo»).
- **Solo TOTP y códigos de respaldo.** No hay «enviar por SMS» ni «enviar por WhatsApp»: son
  canales apagados ([[ADR-035 Canales por defecto]]) y `R-SEG-10` los rechaza para un operador.
- **Estados:** cargando · código vencido · intentos agotados (`DEMASIADOS_INTENTOS`, con espera) ·
  **sin factor enrolado** (`FACTOR_NO_ENROLADO` → deriva a `acceso/enrolamiento`) · éxito → shell.
- **Endpoint:** `POST /sesiones` (paso 2). **Permiso:** ruta pública, sesión a medio abrir.

### 2.0.3 · `acceso/enrolamiento` — Enrolar el TOTP (AF-01, cierre de [[CU-08 Asignar y revocar roles de operador]])
- **Organismos:** `EnrolamientoTOTP` (QR del secreto, confirmación con un código, **entrega de los
  códigos de respaldo una sola vez**, con confirmación explícita de que se guardaron).
- **Es el paso que convierte una asignación de rol en un operador que puede entrar.** Mientras no
  se complete, la persona no abre sesión: lo impide `R-SEG-10`.
- **Endpoints:** `POST /cuenta/factores`, `POST /cuenta/factores/{id}/confirmacion`.

### 2.0.4 · `acceso/recuperacion` — Pedir el restablecimiento (AF-01b · [[CU-09 Cambiar credenciales y solicitar la baja]] §8)
- **Organismos:** `SolicitudRecuperacion` (identificador, envío al canal verificado) y
  `ValidacionToken`.
- **La pantalla no restablece nada**: abre una solicitud. El texto lo dice sin rodeos —«un
  responsable de seguridad tiene que aprobarlo y te vamos a pedir verificación»— para que nadie
  espere un atajo que no existe.
- **Respuesta idéntica exista o no la cuenta.** Enumerar operadores desde el formulario público es
  regalar la mitad del trabajo.
- **Estados:** enviado · token vencido · intentos agotados · **pendiente de aprobación** ·
  `RECUPERACION_ASISTIDA_REQUERIDA`.
- **Endpoints:** `POST /cuenta/recuperacion`, `POST /cuenta/recuperacion/operador`.

### 2.0.5 · `acceso/aprobaciones` — Aprobar restablecimientos y reinscripciones (AF-01b/01c)
- **Ruta privada**, dentro del shell. **Permiso:** `SEGURIDAD_ACCESO_RESTABLECER` para
  restablecer la clave; `SEGURIDAD_FACTOR_REINSCRIBIR` para el factor. Ambos con
  `requiere_mfa`, así que la pantalla pide **reautenticación por paso** antes de confirmar.
- **Organismos:** `TablaDeDatos` con la cola de solicitudes + `PanelDecision` (evidencia de la
  verificación asistida, campo **motivo obligatorio**, aprobar / rechazar).
- **Segregación en pantalla (§0.4):** la solicitud del propio operador **no aparece** en su cola.
  No está deshabilitada: no está.
- **Tras aprobar**, la pantalla muestra el efecto real —sesiones revocadas, dispositivos que
  dejaron de ser confiables— porque `R-SEG-11` lo ejecuta en la misma transacción y el aprobador
  tiene que verlo.
- **Endpoints:** `GET /cuenta/recuperacion/pendientes`, `POST /cuenta/recuperacion/{id}/aprobacion`.

### 2.0.6 · `acceso/reinscripcion-factor` — Perdí el teléfono (AF-01c · [[CU-09 Cambiar credenciales y solicitar la baja]] §9)
- **Organismos:** `SolicitudReinscripcion` (causal escrita, adjunto de la verificación asistida) y,
  ya aprobada, `EnrolamientoTOTP`.
- **Muestra el enfriamiento** con su vencimiento concreto: durante ese plazo el operador entra y
  trabaja, pero las acciones con `requiere_mfa` aparecen **deshabilitadas con el motivo y el
  tiempo restante** (`FACTOR_EN_ENFRIAMIENTO`), no ocultas.
- **Los códigos de respaldo son la salida ordinaria**: esta pantalla es la excepción, y el texto
  lo recuerda.

---

## 2 · Shell y tablero · carril **B** (F6) · `apps/backoffice/src/app/{layout,nucleo}/`

- **`layout/`**: navegación lateral que se arma **según los permisos del token** (un rol de
  cumplimiento no ve el menú de contabilidad). Cabecera con el rol activo y cierre de sesión.
- **`proveedores/ProveedorSesion`**: token en almacenamiento seguro del navegador, bearer en
  cada llamada, `401 → refresh → reintento`, y expone los permisos para el guard de rutas.
- **`organismos/TablaDeDatos`**: lo construye este carril y lo consumen todas las rutas
  (`docs/planes/16 §4`). Es la pieza más reusada del backoffice.
- **Tablero** (AF-02 · [[CU-98 Publicar el tablero de indicadores]]): organismo `PanelKPIs`
  (molécula `TarjetaKPI`) filtrado por la familia de indicadores del rol. `GET /indicadores`.
- **`operacion/estado`** — Estado de la plataforma y sus artefactos (AF-02b): organismo
  `PanelEstadoPlataforma` (tarjetas de salud: servicios arriba/abajo, rezago de outbox y
  réplica, cierres pendientes, verificaciones y reclamos en cola, conciliaciones sin cuadrar,
  reportes por vencer). **Solo lectura**; cada tarjeta enlaza a la pantalla donde se actúa.
  `GET /auditoria/estado`, `GET /indicadores`.

---

## 3 · Operación · carril **B1** (F7) · `apps/backoffice/src/app/rutas/operacion/`

### 3.1 · `operacion/conciliacion` — Conciliar custodia y encaje (AF-09 · [[CU-50 Conciliar la custodia y verificar el encaje]])
- **Permiso:** TESORERIA. **Compone:** `TablaDeDatos` (movimientos vs extracto) +
  `PanelDescuadre` (un descuadre abre evento de riesgo, no se ajusta). **Estados:** los cuatro.
  **Endpoint:** `GET /conciliacion`, `POST /conciliacion/{id}/excepcion`.

### 3.2 · `operacion/cierre-diario` — Cierre diario (AF-10 · [[CU-51 Ejecutar el cierre diario]])
- **Permiso:** TESORERIA. **Compone:** `ResumenCierre` + `Boton` "Sellar el día" con doble
  confirmación. **Endpoint:** `POST /custodia/cierre-diario`.

### 3.3 · `operacion/desembolsos` — Automático por excepción (AF-11 · [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] · [[CU-14 Reversar una transacción]])
- **La pantalla no es una cola de aprobaciones: es el tablero de las excepciones.** Lo rutinario
  se ejecuta **solo**; a la persona le llega únicamente lo que no cumplió alguna condición.
- **Se ejecuta sin intervención humana si se cumplen las seis**, y basta que falle una para que
  no salga: las **ocho reglas de entrega** en verde · monto **bajo el umbral** de la política ·
  **puntaje antifraude** bajo el umbral · beneficiario con **debida diligencia vigente** ·
  cuenta destino **verificada y fuera de enfriamiento** ([[CU-18 Registrar y verificar una cuenta bancaria de destino]]) ·
  **encaje** del día anterior cumplido.
- **Se deriva a una persona** si el monto supera el umbral, si es el **primer pago a esa cuenta**,
  si el puntaje antifraude supera el umbral o hay alerta abierta, si una regla bloqueante quedó
  en rojo, o si el proveedor devolvió un rechazo ambiguo.
- **En el circuito humano sigue el doble control:** CONTABILIDAD **autoriza** (`PanelAprobacion`),
  TESORERIA **ejecuta** (`PanelEjecucion`); ningún operador ve ambos (`R-SEG-04`).
- **Compone:** `PanelPolitica` (las dos listas de condiciones y la versión vigente) +
  `TablaDeDatos` de órdenes con columnas **vía** (automática / humana) y **por qué** + el panel
  del lado que corresponda. **Estados:** los cuatro.
  **Endpoint:** `POST /desembolsos/{id}/autorizar`, `POST /desembolsos/{id}/ejecutar`.

> [!important] Por qué automatizar es más defendible que revisar todo a mano
> Un control que una persona ejecuta cuarenta veces por día es un sello de goma, y el rastro lo
> prueba: la bitácora deja la mediana de tiempo entre que la orden aparece y que alguien la
> aprueba. Derivar solo el 6 % le devuelve al humano el tiempo de mirar en serio.
> Lo que sostiene la automatización ante una inspección son cinco cosas, y las cinco están
> modeladas: la política es **dato con vigencia aprobado por el comité**
> (`politica_interna.aprobada_por_directorio` + `acta_comite_id`); los umbrales viven en catálogo
> con su `base_normativa`; cada ejecución automática guarda [[evaluacion_antifraude]] con puntaje,
> reglas disparadas y versión del motor; las excepciones caen en el circuito de doble control; y
> hay control posterior —conciliación diaria más muestreo de auditoría interna—.
> **La responsabilidad no se automatiza:** responde el oficial que aprobó la regla.

> [!warning] Lo que nunca se automatiza
> Decidir un **reporte de operación sospechosa** ([[CU-44 De alerta de monitoreo a reporte de operación sospechosa]],
> `AP-CU44-02`), **declarar un incumplimiento o sancionar** ([[CU-25 Declarar el incumplimiento con descargo y evidencia]]),
> **levantar un bloqueo de autoridad** ([[CU-17 Bloquear saldo por orden de autoridad]]) y **saltear
> una regla bloqueante**. Ahí la norma pide una persona, con nombre.

> [!danger] Decisión sujeta a confirmación legal
> **No se identificó**, en las fuentes de [[Cumplimiento]] §9, ninguna disposición de ASFI ni de
> la UIF que exija aprobación humana de **cada** desembolso: lo que el Reglamento de riesgo
> operativo (RNSF Libro 3, Título V) exige es control **proporcional al riesgo**, metodología
> aprobada por Directorio y rastro auditable. Eso es lectura de la matriz normativa, **no una
> opinión legal**: [[Cumplimiento]] marca sus umbrales como provisionales (brecha **B-2**) y todo
> el documento pendiente de revisión de abogado (**B-10**).
> Antes de operar con dinero real, esta política pasa por
> [[CU-47 Evaluar el riesgo del producto antes de lanzarlo]] con **no objeción** del comité, y la
> verificación de la fuente primaria sigue el procedimiento de `norma-nueva`.

### 3.4 · `operacion/reclamos` — Reclamos y denuncias (AF-08 · [[CU-52 Atender un reclamo en plazo]] · [[CU-53 Elevar un reclamo a segunda instancia]])
- **Permiso:** SOPORTE / PUNTO_RECLAMO. **Origen:** el caso lo abre el **usuario final** desde
  la app (reclamo o denuncia a otro usuario, [[Flujo de pantallas · app del participante]] §6b);
  entra **catalogado** por categoría.
- **Compone:** `TablaDeDatos` (bandeja **filtrable por categoría** —`COMISION`,
  `DATOS_PERSONALES`, `GRUPO`, `OPERACION_NO_RECONOCIDA`, `SALDO`, `SERVICIO`, denuncia— con
  **plazo guardado** y semáforo de vencimiento) + `FichaReclamo` con `LineaDeTiempo` de debido
  proceso + `PanelResolucion`.
- **La cola solo tiene lo que la política no cerró.** Un `ChipEstado` marca cada caso:
  **auto-resuelto por política** (aparece resuelto, con la política que lo fundó, solo para
  auditoría) o **pendiente de persona** (llegó acá porque ninguna política aplicaba o la
  política lo marcó sensible). El operador decide **solo** estos últimos.
- **La decisión se registra** siempre (motivo, quién, cuándo, o qué política); la segunda
  instancia la resuelve **otro** rol. **Estados:** los cuatro. **Endpoint:** `GET /reclamos`,
  `POST /reclamos/{id}/resolucion`.

### 3.4b · `operacion/politicas-resolucion` — Catálogo de políticas de resolución (AF-08)
- **Permiso:** ADMIN_PLATAFORMA / OFICIAL. **Compone:** `TablaDeDatos` de políticas +
  `EditorDePolitica` (condición, categoría, acción del **catálogo cerrado**, tope leído del
  catálogo) + **`SimuladorDeReglas`** (obligatorio antes de activar: contra casos históricos).
  Es lo que hace que el reclamo se **auto-resuelva** cuando una política aplica y escale a
  persona cuando no (patrón `motor-de-reglas`). **Endpoint:** `POST /reclamos/politicas`,
  `POST /reclamos/politicas/{id}/simulacion`.

### 3.5 · `operacion/roles` — Roles y accesos (AF-17 · [[CU-08 Asignar y revocar roles de operador]])
- **Permiso:** ADMIN_PLATAFORMA. **Compone:** `TablaDeDatos` de operadores +
  `EditorDeRoles` que **rechaza en la UI** (y la base) un par incompatible de segregación.
  **Endpoint:** `GET /roles`, `POST /usuarios/{id}/roles`.

### 3.6 · `operacion/tarifario` — Publicar tarifario (AF-18 · [[CU-34 Publicar un tarifario nuevo con preaviso]])
- **Permiso:** ADMIN_PLATAFORMA/gobierno, con doble control. **Compone:** `FormularioTarifario`
  + `PanelPreaviso`; escribe en `catalogo` ([[ADR-029 Catálogo legible por todos los servicios]]).
  **Endpoint:** `POST /tarifas/tarifarios`.

### 3.7 · `operacion/reportes` — Definir, programar y exportar (AF-19 · [[CU-58 Definir, programar y exportar un reporte]])
- **Compone:** `ConstructorDeReporte` (parámetros validados) + `TablaDeDatos` de ejecuciones +
  `Boton` "Exportar" (cifrado y con vencimiento; hash del resultado). **Endpoint:**
  `POST /reportes/definiciones`, `POST /reportes/{id}/ejecutar`.

### 3.8 · `operacion/fondeo` — QR y cuenta recaudadora (AF-21 · [[CU-99 Dar de alta un proveedor de pago y enrutar el cobro]])
- **Permiso:** ADMIN_PLATAFORMA / TESORERIA, **doble control**. **Qué hace:** modifica el **QR y
  la cuenta** donde entra el **dinero real** que se convierte en saldo, y enruta el cobro al
  proveedor vigente.
- **Compone:** `FormularioInstrumentoFondeo` (cuenta/QR, proveedor, vigencia) + `VistaPreviaQR` +
  `PanelSaludProveedor` (ventana móvil, conmutación no silenciosa) + `HistorialFondeo` (el QR
  anterior nunca se borra) + `PanelAprobacion`/`PanelEjecucion` (segregación). **Preaviso** antes
  de publicar. **Estados:** los cuatro. **Endpoint:** `POST /billetera/instrumentos-fondeo`,
  `POST /qr/enrutamiento`.

### 3.9 · `operacion/mensajeria` — Motor de mensajería (AF-22 · [[CU-83 Enrutar el envío por proveedor de mensajería]] · [[CU-80 Despachar una notificación]])
- **Permiso:** ADMIN_PLATAFORMA. **Qué hace:** administra plantillas, canales y enrutamiento de
  los avisos por **intra-app** (bandeja/push) y **externos** (SMS, WhatsApp, correo).
- **Compone:** `EditorDePlantilla` (versionada; `ChipEstado` de versión activa) +
  `MatrizDeCanales` (evento × canal, con consentimiento y tope) + `PanelRuteoProveedor`
  (`PanelSaludProveedor`) + `TablaDeDatos` de la cola de envío y la cola muerta. **Estados:**
  los cuatro. **Endpoint:** `GET /notificaciones/plantillas`, `POST /notificaciones/plantillas`,
  `POST /notificaciones/enrutamiento`.

---

## 4 · Cumplimiento · carril **B2** (F8) · `apps/backoffice/src/app/rutas/cumplimiento/`

### 4.0 · `cumplimiento/verificaciones` — Revisar y aceptar/rechazar (AF-02c · [[CU-01 Registro y apertura de billetera]] · [[CU-02 Elevar nivel de debida diligencia]])
- **Permiso:** ANALISTA/OFICIAL_CUMPLIMIENTO. **Compone:** `TablaDeDatos` (cola de casos
  pendientes, básica y profunda) + `RevisorDeIdentidad` (visor de documento/selfie/PEP con
  `Boton` "Aceptar" y "Rechazar"). **Rechazar exige causal** y notifica al titular con su
  derecho a subsanar (debido proceso). **La decisión se registra** en el expediente.
  **Estados:** los cuatro (vacío = "sin verificaciones pendientes"). **Endpoint:**
  `GET /cumplimiento/verificaciones`, `POST /usuarios/{id}/verificacion/decision`.

### 4.1 · `cumplimiento/alertas` — Triar alertas (AF-03 · [[CU-44 De alerta de monitoreo a reporte de operación sospechosa]])
- **Permiso:** CUMPLIMIENTO_ALERTAS. **Compone:** `TablaDeDatos` de alertas (prioridad, edad) +
  `PanelTriaje` (descartar con motivo / escalar a caso). **Estados:** los cuatro (vacío = "sin
  alertas abiertas"). **Endpoint:** `GET /cumplimiento/alertas`.

### 4.2 · `cumplimiento/casos` — Caso y ROS (AF-03 · [[CU-41 Detectar umbral y registrar formulario PCC-01]] · [[CU-42 Detectar umbral y registrar ROG]])
- **Compone:** `FichaCaso` (evidencia que ya existe en el sistema) + `PanelROS` — el envío del
  **ROS lo confirma otra identidad** (segregación en pantalla). **Endpoint:**
  `POST /cumplimiento/casos`, `POST /cumplimiento/casos/{id}/ros`.

### 4.3 · `cumplimiento/uif` — Reportes y requerimientos (AF-04 · [[CU-43 Remitir los reportes mensuales a la UIF]] · [[CU-45 Atender un requerimiento de autoridad]])
- **Compone:** `TablaDeDatos` (calendario de remisión con vencimientos y acuse) +
  `FormularioRequerimiento`. **Endpoint:** `GET /uif/reportes`, `POST /uif/reportes/{id}/remision`.

### 4.4 · `cumplimiento/riesgo` — Riesgo y seguridad (AF-06/07 · [[CU-54 Registrar un evento de riesgo operativo]] · [[CU-55 Gestionar un incidente de seguridad]] · [[CU-56 Ejecutar una prueba de continuidad]])
- **Permiso:** RESPONSABLE_RIESGOS / RESPONSABLE_SEGURIDAD. **Compone:** `TablaDeDatos` de
  eventos/incidentes + `FichaIncidente`. **Endpoint:** `GET /auditoria/eventos-riesgo`,
  `POST /auditoria/incidentes`.

### 4.5 · `cumplimiento/gobierno` — Comité (AF-20 · [[CU-94 Elevar una decisión al comité de gobierno]])
- **Compone:** `TablaDeDatos` de decisiones + `ActaComite` (voto nominal, quórum, abstención
  registrada). El efecto se aplica en la **misma transacción** que cierra el acta.
  **Endpoint:** `POST /cumplimiento/comite/actas`.

---

## 5 · Contabilidad y ERP · carril **B3** (F13) · `apps/backoffice/src/app/rutas/contabilidad/`

| Ruta | AF · CU | Organismos | Endpoint |
| --- | --- | --- | --- |
| `contabilidad/periodo` | AF-12 · [[CU-100 Abrir y cerrar el período contable]] | `PanelPeriodo` (abrir/cerrar con confirmación) | `POST /erp/periodos/{id}/cierre` |
| `contabilidad/presupuesto` | AF-13 · [[CU-101 Presupuestar por centro de costo]] | `TablaDeDatos` + `EditorPresupuesto` | `POST /erp/presupuestos` |
| `contabilidad/compras` | AF-13 · [[CU-102 Dar de alta un tercero comercial y su orden de compra]] · [[CU-103 Registrar y pagar una factura de proveedor]] | `TablaDeDatos` + `FichaFactura` (**registra ≠ paga**) | `POST /erp/ordenes-compra`, `POST /erp/facturas` |
| `contabilidad/cobros` | AF-13 · [[CU-104 Cobrar una cuenta por cobrar]] | `TablaDeDatos` de CxC | `POST /erp/cuentas-por-cobrar/{id}/cobro` |
| `contabilidad/activos` | AF-14 · [[CU-105 Depreciar un activo fijo]] | `TablaDeDatos` + `PanelDepreciacion` | `POST /erp/activos/{id}/depreciacion` |
| `contabilidad/estados` | AF-14 · [[CU-106 Generar el estado financiero del período]] | `VisorEstadoFinanciero` | `POST /erp/estados-financieros` |

Todas con los cuatro estados; el permiso es `CONTABILIDAD_ERP_*` según la acción, y el pago de
una factura lo ejecuta **Tesorería**, no quien la registró.

---

## 6 · Publicidad · carril **B4** (F14) · `apps/backoffice/src/app/rutas/publicidad/`

| Ruta | AF · CU | Organismos | Endpoint |
| --- | --- | --- | --- |
| `publicidad/partners` | AF-15a · socios comerciales | `TablaDeDatos` + `FormularioPartner` | `POST /publicidad/socios` |
| `publicidad/anunciantes` | AF-15b · [[CU-110 Dar de alta un anunciante y su cuenta publicitaria]] | `TablaDeDatos` + `FormularioAnunciante` | `POST /anunciantes` |
| `publicidad/campanas` | AF-15 · [[CU-111 Crear y aprobar una campaña publicitaria]] | `TablaDeDatos` + `PanelAprobacionCampana` (**gestionar ≠ aprobar**) | `POST /campanas`, `POST /campanas/{id}/aprobacion` |
| `publicidad/moderacion` | AF-16 · [[CU-112 Moderar una pieza creativa]] | `ColaModeracion` (MODERADOR_CONTENIDO) | `POST /publicidad/piezas/{id}/moderacion` |
| `publicidad/liquidacion` | AF-16 · [[CU-114 Liquidar y facturar el gasto publicitario]] | `TablaDeDatos` de liquidaciones | `POST /publicidad/liquidaciones` |

---

## 7 · Organismos que el backoffice suma al sistema de diseño

Los construye **F1-W** (`packages/ui`, biblioteca Angular) o el shell **B** (F6, `TablaDeDatos`), y los carriles
B1–B4 solo los componen. Entra al alcance de `docs/planes/11 · Fases F0 y F1`:

| Organismo | Área | Carril |
| --- | --- | --- |
| `TablaDeDatos` (toolbar, filtros, orden, selección, virtualización), `PanelKPIs` (`TarjetaKPI`), `PanelEstadoPlataforma` | shell/tablero | B (F6) |
| `PanelDescuadre`, `ResumenCierre`, `PanelAprobacion`/`PanelEjecucion`, `FichaReclamo` (`LineaDeTiempo`), `PanelResolucion`, `EditorDePolitica`/`SimuladorDeReglas`, `EditorDeRoles`, `FormularioTarifario`/`PanelPreaviso`, `ConstructorDeReporte`, `FormularioInstrumentoFondeo`/`VistaPreviaQR`/`HistorialFondeo`, `EditorDePlantilla`/`MatrizDeCanales`/`PanelRuteoProveedor` | operación | B1 (F7) |
| `RevisorDeIdentidad`, `PanelTriaje`, `FichaCaso`, `PanelROS`, `FormularioRequerimiento`, `FichaIncidente`, `ActaComite` | cumplimiento | B2 (F8) |
| `PanelPeriodo`, `EditorPresupuesto`, `FichaFactura`, `PanelDepreciacion`, `VisorEstadoFinanciero` | contabilidad | B3 (F13) |
| `FormularioPartner`, `FormularioAnunciante`, `PanelAprobacionCampana`, `ColaModeracion` | publicidad | B4 (F14) |
| `PanelSaludProveedor` (compartido por fondeo y mensajería) | transversal | sube a `packages/ui` |

**Regla de subida:** `TablaDeDatos`, `PanelAprobacion`/`PanelEjecucion` y `LineaDeTiempo` son
transversales a operación/cumplimiento/contabilidad → suben a `packages/ui`; las fichas y
paneles específicos de un dominio viven en su ruta. Los **mismos tokens y átomos** que la app
móvil ([[Flujo de pantallas · app del participante]] §7): el backoffice no es un segundo
sistema de diseño, es el mismo portado a densidad de escritorio.

## 8 · CRUD y ciclo de vida por recurso

Cada pantalla de gestión es un CRUD completo sobre `TablaDeDatos`; la columna **Borrar** dice
qué significa la baja en cada caso (nunca es un `DELETE` físico sobre dinero). "Versión" marca
los recursos donde **actualizar = nueva vigencia**.

| Recurso | Crear | Leer | Actualizar | Borrar (soft delete) | Servicio |
| --- | --- | --- | --- | --- | --- |
| **Roles de operador** | `POST /roles` | `GET /roles`, `/roles/{id}` | `PATCH /usuarios/{id}/roles` (respeta segregación) | `DELETE /usuarios/{id}/roles/{rol}` (revoca) | identidad |
| **Partner / socio comercial** | `POST /publicidad/socios` | `GET /publicidad/socios`, `/{id}` | `PUT /publicidad/socios/{id}` | `POST /publicidad/socios/{id}/baja` (desactiva) | publicidad |
| **Anunciante y cuenta publicitaria** | `POST /anunciantes` | `GET /anunciantes`, `/{id}` | `PUT /anunciantes/{id}` | `POST /anunciantes/{id}/suspension` | publicidad |
| **Campaña / conjunto / anuncio** | `POST /campanas` | `GET /campanas`, `/campanas/{id}` | `PUT /campanas/{id}` (en borrador) · `POST /campanas/{id}/aprobacion` | `POST /campanas/{id}/pausa` · archivar | publicidad |
| **Pieza creativa** | `POST /publicidad/piezas` | `GET …/piezas` | reemplazo = nueva pieza | `POST …/piezas/{id}/rechazo` (moderación) | publicidad |
| **Política de resolución de reclamos** | `POST /reclamos/politicas` (simular antes) | `GET /reclamos/politicas`, `/{id}` | **versión nueva** | `POST /reclamos/politicas/{id}/desactivacion` | cumplimiento |
| **Plantilla de mensaje** | `POST /notificaciones/plantillas` | `GET …/plantillas`, `/{id}/versiones` | **versión nueva** (la anterior queda) | `POST …/plantillas/{id}/baja` | notificaciones |
| **Canal / enrutamiento** | `POST /notificaciones/enrutamiento` | `GET …/enrutamiento` | `PUT` (prioridad, proveedor) | desactivar canal | notificaciones |
| **Tarifario** | `POST /tarifas/tarifarios` (doble control) | `GET /tarifas/tarifarios`, `/{id}` | **vigencia nueva** con preaviso | reemplazo por vigencia | tarifas |
| **Instrumento de fondeo / QR** | `POST /billetera/instrumentos-fondeo` | `GET …/instrumentos-fondeo`, historial | **vigencia nueva** (doble control) | `POST …/{id}/baja` (queda en historial) | nucleo-financiero + aportes |
| **Definición de reporte** | `POST /reportes/definiciones` | `GET /reportes/definiciones`, ejecuciones | `PUT /reportes/definiciones/{id}` | `POST …/{id}/baja` | auditoria |
| **Centro de costo / presupuesto** | `POST /erp/…` | `GET /erp/…` | `PUT` (período abierto) | cerrar/anular partida | erp |
| **Tercero comercial / orden de compra** | `POST /erp/terceros`, `/ordenes-compra` | `GET /erp/…` | `PUT` (antes de facturar) | `POST /erp/ordenes-compra/{id}/anulacion` | erp |
| **Activo fijo / categoría** | `POST /erp/activos`, `/categorias-activo` | `GET /erp/…` | `PUT` (datos no contables) | dar de baja el activo (con asiento) | erp |
| **Reclamo (lado operador)** | lo crea el usuario | `GET /reclamos`, `/reclamos/{id}` | `POST /reclamos/{id}/resolucion` | no se borra: se resuelve/cierra | cumplimiento |
| **Asientos, cierres, facturas, movimientos** | `POST` | `GET` | **append-only** | **no aplica** — se corrige con el inverso | erp / nucleo-financiero |

> **Regla de oro de la columna Borrar.** Todo lo que **deba** poder borrarse se puede — como
> **soft delete**: se desactiva conservando su historia (estado + fecha), no desaparece de la
> base. La **única excepción** es lo financiero: nada que toque el libro, un asiento, un evento
> o la bitácora se borra ni se edita (append-only,
> [[ADR-027 Infraestructura de mensajería en el modelo]], `contabilidad-partida-doble`); se
> corrige con el **movimiento inverso**. Por eso "eliminar" en el backoffice es casi siempre
> **dar de baja** (soft delete), no `DELETE` físico.

## 9 · Notas de modelo — huecos a declarar antes de implementar

Estos flujos se apoyan en tablas que ya existen, salvo siete extensiones que hay que **declarar
en la bóveda** (docs/entidades/*.puml + restricciones + CU) antes de escribir código. Se listan
acá para que no queden implícitas:

1. **Denuncia entre usuarios.** Hoy existe `reclamo_cliente` catalogado y `resena_participante`
   moderada. La **denuncia** como categoría/tabla propia y su **enlace al circuito de
   incumplimiento/sanción del módulo 08** (con debido proceso del denunciado) es nueva.
2. **Política de resolución de reclamos.** El motor (`regla_*`, skill `motor-de-reglas`) existe,
   pero **aplicarlo a la auto-resolución de reclamos** —catálogo de políticas por categoría con
   su acción y su tope, y el enlace `reclamo_cliente` ⇄ política que lo resolvió— es una
   extensión a modelar.
3. **Estado de plataforma/artefactos.** `AF-02b` es una **proyección de lectura** (observabilidad
   + indicadores) sobre datos que ya existen; conviene definir la vista/endpoint `GET /auditoria/estado`
   como proyección, no como tabla nueva (skill `lecturas-proyecciones`).
4. **Política de token sin perfil de usuario.** `politica_token` tiene una fila por `proposito` y
   `vigente_desde`: **no puede** decir «para operadores, 8 minutos y solo aplicación autenticadora;
   para participantes, 15 minutos y correo». Endurecer la fila global castigaría al participante.
   Mientras el hueco esté abierto, el límite del operador lo imponen `R-SEG-10` y `R-SEG-11`, que
   no dependen de esa tabla; cerrarlo exige una columna nueva y eso es cambio de modelo
   (`boveda-modelo` + ADR), nunca una decisión de implementación
   ([[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]] §Consecuencias).
   **Lo mismo vale para el plazo de enfriamiento de AF-01c**: hoy no hay columna donde vivir, así
   que se parametriza como catálogo o se declara junto con la anterior.
5. **Solicitud de restablecimiento de operador.** El flujo AF-01b exige *quién aprobó*, y hoy
   ninguna tabla guarda al aprobador de un restablecimiento: `token_verificacion` no tiene
   `aprobado_por`. Mientras tanto la aprobación queda en [[bitacora_evento]] —que es prueba
   suficiente para auditar, pero **no** permite que la base rechace una autoaprobación—. La regla
   la sostiene la aplicación; cerrarla en el motor exige la columna.
6. **Permisos que los CU exigen y el catálogo no tiene.** 24 códigos
   (`COBRANZA_GESTIONAR`, `ORGANIZADORES_SANCIONAR`, `TESORERIA_OPERAR`…) aparecen en la
   columna «Exige» de un caso de uso y no existen en `infra/seeders/minimos/`. **No se
   inventan**: cada uno necesita `recurso`, `accion`, `requiere_mfa` y de qué rol cuelga,
   y eso lo decide seguridad de la información ([[Seguridad]] §7 S-8).
   `scripts/verificar_seguridad.py` los lista en cada corrida para que el hueco no se
   vuelva invisible por costumbre.
7. **Tres propósitos de token sin canal entregable.** `VERIFICACION_TELEFONO`,
   `CAMBIO_CORREO` e `INICIO_SESION_SIN_CONTRASENA` solo admiten canales cuyo adaptador
   está apagado ([[ADR-035 Canales por defecto]]). El riesgo no es el flujo trabado: es
   que alguien encienda SMS «temporalmente» y reabra lo que `R-SEG-10` cerró
   ([[Seguridad]] §7 S-9).

Todo lo demás (fondeo/QR, mensajería, ERP, publicidad, roles, tarifario, reportes, verificaciones)
usa tablas y CU existentes.

## Ver también

[[Flujo funcional · usuario administrador]] · `docs/planes/16 · Carriles de frontend` ·
`docs/planes/11 · Fases F0 y F1` · [[Flujo de pantallas · app del participante]] ·
[[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]] · [[Seguridad]] ·
[[ADR-004 Frontend]] · [[ADR-031 Lecturas, réplica y rol auditor]] · `disenar-frontend` ·
`web-backoffice` · `roles-y-accesos`
