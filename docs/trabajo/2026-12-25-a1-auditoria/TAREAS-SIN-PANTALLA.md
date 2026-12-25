# Triage de las tareas «sin pantalla» (pedido de E13 vía la orquestadora)

Fuente: `apps/backoffice/src/app/nucleo/tareas/tareas-que-no-cierran.txt` en `claude/e13-roles-test-20261225` (30459ef87).
A1 clasifica cada operación donde **un rol del personal tiene el permiso y ninguna pantalla del backoffice la ofrece**,
respondiendo (a) ¿alguien la necesita en una pantalla, y quién?, (b) ¿la hace el sistema o es de prueba?, (c) ¿se hace por otro camino?
Verificación por lectura de rutas/dominio (no una por una en runtime); donde no tengo evidencia suficiente lo marco **CONFIRMAR**.
Las que mueven plata o tocan compras/cobros/recargas/desembolsos van como **ESPERA-USUARIO** (solo marcadas, decisión del usuario).

## A · Sistema o prueba — NO necesita pantalla de personal
- `POST /qr/simulador/avisos-de-pago` — PRUEBA (simulador de pasarela). Confirmo a E13.
- `POST /aportes/periodos/{periodoId}/obligaciones` — SISTEMA (al abrir el período se generan las obligaciones). Confirmo.
- `POST /inversiones/devengos` — SISTEMA (job de devengo). Confirmo.
- `POST /inversiones/instrucciones/reintento` — SISTEMA (reintento automático). Confirmo. (Matiz: un reintento MANUAL de ops podría querer botón; CONFIRMAR con inversiones.)
- `POST /inversiones/productos/sincronizacion` — SISTEMA (sync con aliado). Confirmo.
- `POST /inversiones/valores-cuota/sincronizacion` — SISTEMA (sync de valor cuota). Confirmo.
- `POST /reputacion/bloques` — SISTEMA (cálculo de reputación). Confirmo.
- `POST /reputacion/bloques/desde-el-mayor` — SISTEMA (recálculo desde el mayor). Confirmo.
- `POST /reputacion/eventos` — SISTEMA (la reputación es consecuencia de hechos, no un campo que se escribe a mano; regla 91.4.2). Confirmo.
- `POST /reputacion/puntajes` — SISTEMA. Confirmo.
- `POST /reputacion/snapshots` — SISTEMA. Confirmo.
- `POST /reputacion/insignias/evaluacion` — SISTEMA (evaluación programada). Confirmo.
- `POST /reputacion/riesgo/evaluacion` — SISTEMA (evaluación de riesgo programada). Confirmo.
- `POST /notificaciones` — SISTEMA (despacho de notificaciones). Confirmo.

## B · Portal del NEGOCIO / anunciante (no es del personal; va en la app del socio)
- `POST|PATCH|DELETE /socios/{socioId}/productos…`, `/fotos…`, `/imagen`, `/estado`, `PUT /fotos/orden` — el dueño del negocio gestiona su catálogo desde SU portal, no el personal. Confirmo a E13.
- `PATCH /socios/{socioId}/usuarios/{representanteId}` — gestión de representantes del socio = portal del negocio. Confirmo.
- `POST /publicidad/piezas-creativas` — del ANUNCIANTE (su portal), salvo que el personal cargue piezas por él. CONFIRMAR con publicidad quién las sube.

## C · Centro de ayuda / app de la persona (no backoffice)
- `DELETE|PUT /identidad/tutoriales/progreso/{tutorialId}` — lo usa el centro de ayuda (packages/tutoriales), es de la persona. Confirmo a E13.

## D · NECESITA pantalla de personal (un humano decide) — con el rol probable
- `POST /cribados/{cribadoId}/resolucion` — OFICIAL/ANALISTA_CUMPLIMIENTO resuelve una coincidencia de cribado. SÍ.
- `POST /cumplimiento/diligencias/{diligenciaId}/segunda-revision` — ANALISTA/SUPERVISOR_CUMPLIMIENTO (4 ojos KYC). SÍ.
- `POST /cumplimiento/usuarios/{usuarioId}/diligencia` — CUMPLIMIENTO eleva/ajusta diligencia. SÍ.
- `POST /cumplimiento/comites/sesiones` — sesión de comité (gobierno). SÍ.
- `POST /cumplimiento/seguridad/incidentes` (+`/notificaciones`, `/reportes`) — RESPONSABLE_SEGURIDAD abre incidente y sus avisos/reportes. SÍ.
- `POST /cumplimiento/riesgos/eventos` — evento de riesgo registrado por un humano (vs la evaluación automática de reputación). CONFIRMAR si es humano o sistema.
- `POST /auditoria/derechos` — derechos sobre datos personales (ARCO): atención humana. SÍ.
- `POST /organizadores/{organizadorId}/sanciones` (+`/sanciones/{id}/resolucion`) — debido proceso del organizador (humano). SÍ.
- `POST /incumplimientos/{expedienteId}/descargo/apelacion/resolucion` — resolver la apelación (humano, 4 ojos). SÍ.
- `POST /cobranza/restricciones/{restriccionId}/levantamiento` — levantar restricción a un deudor (humano, debido proceso). SÍ.
- `POST /reputacion/resenas/{resenaId}/moderacion` — MODERADOR_CONTENIDO (humano). SÍ (contradigo a E13: aunque la reputación se calcula, moderar una reseña es decisión humana).
- `POST /reputacion/riesgo/alertas/{alertaId}/cierre` — cerrar una alerta de riesgo (humano). SÍ.
- `POST /reputacion/insignias/{otorgadaId}/revocacion` — revocar insignia (humano). SÍ.
- `POST /reputacion/eventos/{eventoId}/compensacion` — compensar un evento de reputación (humano, corrige). SÍ.
- `POST /grupos/{grupoId}/administrador/sustitucion` — sustituir al administrador de un grupo (ops, humano). SÍ.
- `POST /identidad/medidas-cuenta/{expedienteId}/notificacion` — notificar una medida de cuenta (humano/proceso). CONFIRMAR si lo dispara el sistema.
- `POST /usuarios/{usuarioId}/titularidad/verificacion` — verificar titularidad (KYC humano). SÍ.
- `PUT /usuarios-internos/{id}/roles` — asignar roles al personal (ADMIN_PLATAFORMA / INTERNAL_IDENTITY_ADMIN). SÍ.
- `POST /automatizacion/reglas` (+`/{reglaId}/activacion`) — configurar/activar reglas automáticas (ops/admin, humano). SÍ.
- `POST /tarifas/segmentos` — definir segmentos de tarifa (finanzas/producto, humano). SÍ.
- `POST /reportes/exportaciones/{exportacionId}/descargas` — descargar una exportación (humano; cruza con CU-193 export del mayor). SÍ.
- `POST /notificaciones/avisos-internos` — publicar un aviso interno al personal (humano). CONFIRMAR (podría ser sistema).
- `POST /publicidad/socios-comerciales` (+`/{socioId}/verificacion`) — alta/verificación KYB del socio por el personal. SÍ (si no es portal).

## E · MUEVE PLATA / compras-cobros-recargas-desembolsos → necesita pantalla, pero ESPERA DECISIÓN DEL USUARIO (solo marcadas)
- `POST /billetera/bloqueos` — bloqueo por autoridad. [ESPERA-USUARIO]
- `POST /billetera/reversos` (+`/{solicitudId}/autorizacion`) — reverso 4 ojos. [ESPERA-USUARIO]
- `POST /billetera/recargas/{ordenId}/acreditacion` — acreditar recarga (Tesorería). [ESPERA-USUARIO]
- `POST /comisiones/{devengoId}/devoluciones` (+`/devoluciones/{id}/autorizacion`) — devolución de comisión 4 ojos. [ESPERA-USUARIO]
- `POST /desembolsos/{ordenId}/anulacion` — anular desembolso. [ESPERA-USUARIO]
- `POST /facturas` — emitir factura. [ESPERA-USUARIO]
- `POST /pagos/proveedores` — pago a proveedor. [ESPERA-USUARIO]
- `POST /pagos/reembolsos/{reembolsoId}/aprobacion` — aprobar reembolso. [ESPERA-USUARIO]
- `POST /pagos/{pagoId}/disputas` — abrir disputa de pago. [ESPERA-USUARIO]
- `POST /tarifas/liquidaciones/{periodo}/cierre` — cierre de liquidación (toca plata del período). [ESPERA-USUARIO]
- ERP con plata/compras: `POST /erp/facturas-de-proveedor`, `/erp/ordenes-de-compra`, `/erp/cuentas-por-cobrar`, `/erp/presupuestos`(+`/aprobacion`), `/erp/periodos/{id}/depreciaciones`, `/erp/terceros`, `/erp/ejercicios`. [ESPERA-USUARIO] (compras/cobros/finanzas grandes)

## Resumen para la orquestadora
- **De prueba/sistema (A):** 14 — no necesitan pantalla de personal.
- **Portal del negocio/anunciante (B):** las `/socios/*` y (a confirmar) `piezas-creativas`.
- **App de la persona/centro de ayuda (C):** `/identidad/tutoriales/progreso`.
- **Necesitan pantalla de personal (D):** ~22, con rol probable arriba.
- **Mueven plata / esperan decisión del usuario (E):** ~18, solo marcadas.
- **CONFIRMAR (no me alcanza la evidencia):** inversiones/instrucciones/reintento (manual?), cumplimiento/riesgos/eventos (humano/sistema), identidad/medidas-cuenta/notificacion, notificaciones/avisos-internos, publicidad/piezas-creativas y socios-comerciales (portal vs personal).
- Los 6 de **SUPER_ADMIN** (catálogos de auditoría + incidentes de plataforma) quedan como «esperan que se decida qué conserva SUPER_ADMIN» (grupo aparte del archivo).

Contradicciones a la primera lectura de E13: moví **moderación de reseñas, cierre de alertas de riesgo, revocación de insignia y compensación de evento** de «reputación = sistema» a **D (humano)**: la reputación se *calcula*, pero esas cuatro son *decisiones* de una persona.
