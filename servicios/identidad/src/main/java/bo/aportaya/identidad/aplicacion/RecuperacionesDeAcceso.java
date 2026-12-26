package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ActoDeGobierno;
import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.infraestructura.CandadoDePersona;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.RecuperacionesRepositorio;
import bo.aportaya.identidad.web.generado.modelo.SalidaRecuperaciones;
import bo.aportaya.identidad.web.generado.modelo.SolicitudDeRecuperacion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recuperacion asistida a cuatro ojos (P-4, ADR-038 §4 y §5, CU-09 §11): pedido, aprobacion de OTRA
 * persona, enfriamiento y, recien entonces, la invitacion de un solo uso.
 *
 * <p>El pedido es publico y NO revela nada: responde igual exista o no el correo, este o no activo el
 * operador, haya o no un pedido vivo. La invitacion siempre va al correo registrado, nunca a uno que
 * escriba quien pide.
 */
@Service
public class RecuperacionesDeAcceso {

    private static final Logger BITACORA = LoggerFactory.getLogger(RecuperacionesDeAcceso.class);

    private final Datos datos;
    private final RecuperacionesRepositorio solicitudes;
    private final EmisorDeInvitaciones invitaciones;
    private final BitacoraDeCuenta bitacora;
    private final ReglasDeGobierno reglas;
    private final Reloj reloj;
    private final CredencialRepositorio credenciales;
    private final Duration esperaEntreRecuperaciones;
    private final Duration enfriamiento;
    private final Duration vigenciaDelPedido;
    private final int limitePorOmision;
    private final int limiteMaximo;
    private final int tanda;

    public RecuperacionesDeAcceso(
            Datos datos,
            RecuperacionesRepositorio solicitudes,
            EmisorDeInvitaciones invitaciones,
            BitacoraDeCuenta bitacora,
            ReglasDeGobierno reglas,
            Reloj reloj,
            CredencialRepositorio credenciales,
            @Value("${aportaya.acceso.recuperacion.espera-entre-clave-y-factor:PT72H}")
                    Duration esperaEntreRecuperaciones,
            @Value("${aportaya.acceso.recuperacion.enfriamiento:PT24H}") Duration enfriamiento,
            @Value("${aportaya.acceso.recuperacion.vigencia-del-pedido:P7D}") Duration vigenciaDelPedido,
            @Value("${aportaya.acceso.recuperacion.limite-por-omision:25}") int limitePorOmision,
            @Value("${aportaya.acceso.recuperacion.limite-maximo:100}") int limiteMaximo,
            @Value("${aportaya.acceso.recuperacion.tanda:50}") int tanda) {
        this.datos = datos;
        this.solicitudes = solicitudes;
        this.invitaciones = invitaciones;
        this.bitacora = bitacora;
        this.reglas = reglas;
        this.reloj = reloj;
        this.credenciales = credenciales;
        this.esperaEntreRecuperaciones = esperaEntreRecuperaciones;
        this.enfriamiento = enfriamiento;
        this.vigenciaDelPedido = vigenciaDelPedido;
        this.limitePorOmision = limitePorOmision;
        this.limiteMaximo = limiteMaximo;
        this.tanda = tanda;
    }

    /** Siempre termina bien: lo que ocurrio (o no) es asunto del expediente, no de la respuesta. */
    @Transactional
    public void solicitar(String correo, String alcance, String motivo, InvitacionesDeCuenta.Origen origen) {
        OffsetDateTime ahora = ahora();
        AlcanceDeCuenta pedido = AlcanceDeCuenta.dePedido(alcance)
                .orElseThrow(() -> new IllegalArgumentException("alcance de recuperacion desconocido"));
        datos.conContexto(ContextoSesion.deSistema(InvitacionesDeCuenta.PROCESO, origen.traza()), dsl -> {
            var operador = solicitudes.operadorActivoPorCorreo(dsl, correo);
            if (operador.isEmpty()) {
                return null;
            }
            UUID id = UUID.randomUUID();
            String texto = motivo == null || motivo.isBlank() ? "Pedido del propio operador" : motivo.strip();
            if (solicitudes.abrir(dsl, id, operador.get().usuarioId(), pedido.name(), null, texto, ahora)) {
                bitacora.registrar(
                        dsl,
                        BitacoraDeCuenta.Accion.RECUPERACION_SOLICITADA,
                        operador.get().usuarioId(),
                        new BitacoraDeCuenta.Actor(
                                operador.get().usuarioId(),
                                BitacoraDeCuenta.ROL_DEL_TITULAR,
                                BitacoraDeCuenta.ORIGEN_PUBLICO),
                        texto,
                        Map.of("alcance", pedido.name(), "solicitudId", id.toString()),
                        UUID.fromString(origen.traza().id()),
                        ahora);
            }
            return null;
        });
    }

    /** D9 (H7.S5.M2 fila 11): una fila de rastro por titular listado, misma transaccion; sin origen no se lee. */
    @Transactional
    public SalidaRecuperaciones listar(
            String estado,
            Integer limite,
            OffsetDateTime antesDe,
            UUID antesDeId,
            ContextoSesion ctx,
            String ipOrigen) {
        int tope = limite == null ? limitePorOmision : Math.max(1, Math.min(limite, limiteMaximo));
        OffsetDateTime ahora = ahora();
        List<SolicitudDeRecuperacion> filas = datos.conContexto(ctx, dsl -> {
            List<SolicitudDeRecuperacion> leidas = solicitudes.listar(dsl, estado, tope + 1, antesDe, antesDeId);
            leidas.stream()
                    .map(SolicitudDeRecuperacion::getUsuarioId)
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            persona,
                            "FICHA_PARTICIPANTE",
                            "CU-09: bandeja de recuperaciones (SEGURIDAD_ACCESO_RESTABLECER)",
                            ipOrigen,
                            ahora));
            return leidas;
        });
        SalidaRecuperaciones salida = new SalidaRecuperaciones();
        List<SolicitudDeRecuperacion> pagina = filas.size() > tope ? filas.subList(0, tope) : filas;
        salida.setItems(pagina);
        if (filas.size() > tope) {
            SolicitudDeRecuperacion ultima = pagina.get(pagina.size() - 1);
            salida.setSiguienteAntesDe(ultima.getSolicitadaEn());
            salida.setSiguienteAntesDeId(ultima.getId());
        }
        return salida;
    }

    @Transactional
    public SolicitudDeRecuperacion aprobar(UUID id, String motivo, String evidenciaMfa, ContextoSesion ctx) {
        // ADR-038 §3: aprobar es una accion que mueve el acceso de otra persona; exige step-up del aprobador.
        reglas.exigirStepUp(ctx, evidenciaMfa, ActoDeGobierno.APROBAR_RECUPERACION, id);
        return decidir(id, motivo, ctx, true);
    }

    @Transactional
    public SolicitudDeRecuperacion rechazar(UUID id, String motivo, ContextoSesion ctx) {
        return decidir(id, motivo, ctx, false);
    }

    private SolicitudDeRecuperacion decidir(UUID id, String motivo, ContextoSesion ctx, boolean aprobar) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            // Primero la persona y despues la solicitud: un ingreso con autenticador la cancela, con el candado tomado.
            solicitudes.porId(dsl, id).ifPresent(s -> CandadoDePersona.tomar(dsl, s.getUsuarioId()));
            var fila = solicitudes
                    .paraDecidir(dsl, id)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(9, 11), "No encontramos esa solicitud."));
            UUID titular = fila.get("usuario_id", UUID.class);
            // Nadie decide su propia recuperacion. La base tambien lo rechaza (R-SEG-16); esto da el error claro.
            if (titular.equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(9, 9), "No podes decidir tu propia solicitud: lo hace otra persona.");
            }
            String estado = fila.get("estado", String.class);
            UUID decidioAntes = fila.get("decidida_por", UUID.class);
            boolean repeticion = aprobar
                    && ctx.usuarioId().equals(decidioAntes)
                    && ("APROBADA".equals(estado) || "EMITIDA".equals(estado) || "COMPLETADA".equals(estado));
            if (repeticion) {
                return solicitudes.porId(dsl, id).orElseThrow();
            }
            if (!"PENDIENTE".equals(estado)) {
                throw new ErrorDeNegocio(CodigoError.de(9, 12), "Esa solicitud ya fue decidida o venció.");
            }
            String alcance = fila.get("alcance", String.class);
            if (aprobar && solicitudes.seEncadena(dsl, titular, alcance, ahora.minus(esperaEntreRecuperaciones))) {
                throw new ErrorDeNegocio(
                        CodigoError.de(9, 13),
                        "Esa persona tiene otra recuperacion en curso o reciente. Clave y autenticador no se"
                                + " restablecen juntos: espera a que pase el plazo.");
            }
            boolean escrito = aprobar
                    ? solicitudes.aprobar(dsl, id, ctx.usuarioId(), motivo, ahora, ahora.plus(enfriamiento))
                    : solicitudes.rechazar(dsl, id, ctx.usuarioId(), motivo, ahora);
            if (!escrito) {
                throw new ErrorDeNegocio(CodigoError.de(9, 12), "Esa solicitud ya fue decidida o venció.");
            }
            int cerradas = aprobar && AlcanceDeCuenta.FACTOR.name().equals(alcance)
                    ? cerrarSesionesDelTitular(dsl, titular, ahora)
                    : 0;
            SolicitudDeRecuperacion actualizada = solicitudes.porId(dsl, id).orElseThrow();
            bitacora.registrar(
                    dsl,
                    aprobar
                            ? BitacoraDeCuenta.Accion.RECUPERACION_APROBADA
                            : BitacoraDeCuenta.Accion.RECUPERACION_RECHAZADA,
                    titular,
                    new BitacoraDeCuenta.Actor(ctx.usuarioId(), ctx.rol(), BitacoraDeCuenta.ORIGEN_PANEL),
                    motivo,
                    Map.of(
                            "alcance", actualizada.getAlcance(),
                            "solicitudId", id.toString(),
                            "sesionesCerradas", cerradas),
                    UUID.fromString(ctx.traza().id()),
                    ahora);
            return actualizada;
        });
    }

    /** CU-196: un telefono perdido puede tener la sesion abierta; no se espera las 24 h del enfriamiento para cortarla. */
    private int cerrarSesionesDelTitular(DSLContext dsl, UUID titular, OffsetDateTime ahora) {
        return Datos.comoSistema(dsl, () -> {
            credenciales.quitarConfianza(dsl, titular);
            return credenciales.cerrarSesiones(
                    dsl, titular, Optional.empty(), "Cambio de autenticador aprobado", ahora);
        });
    }

    /**
     * El trabajo: emite la invitacion de las aprobadas cuyo enfriamiento ya paso y cierra lo abandonado.
     * Dos corridas (o dos replicas) no emiten dos veces: la fila se toma con SKIP LOCKED y la transicion
     * lleva su precondicion.
     *
     * @return cuantas invitaciones emitio
     */
    @ConTurno
    @Transactional
    public int emitirLasQueYaPuedenSalir(Traza traza) {
        OffsetDateTime ahora = ahora();
        ContextoSesion ctx = ContextoSesion.deSistema(InvitacionesDeCuenta.PROCESO, traza);
        return datos.conContexto(ctx, dsl -> {
            solicitudes.vencerLoAbandonado(dsl, ahora, ahora.minus(vigenciaDelPedido));
            int emitidas = 0;
            for (var aprobada : solicitudes.listasParaEmitir(dsl, ahora, tanda)) {
                boolean activo = dsl.fetchExists(dsl.selectOne()
                        .from("identidad.usuario")
                        .where("id = ? AND estado = 'ACTIVO'", aprobada.usuarioId()));
                if (!activo) {
                    solicitudes.vencer(dsl, aprobada.id());
                    continue;
                }
                AlcanceDeCuenta alcance =
                        AlcanceDeCuenta.dePedido(aprobada.alcance()).orElseThrow();
                UUID token;
                try {
                    token = invitaciones.emitirYEnviar(
                            dsl,
                            aprobada.usuarioId(),
                            alcance,
                            BitacoraDeCuenta.Accion.RECUPERACION_EMITIDA,
                            new BitacoraDeCuenta.Actor(
                                    InvitacionesDeCuenta.PROCESO, ctx.rol(), BitacoraDeCuenta.ORIGEN_TAREA),
                            "Enfriamiento cumplido",
                            UUID.fromString(traza.id()),
                            "0.0.0.0",
                            "tarea-programada");
                } catch (IllegalStateException sinCorreo) {
                    // Un operador sin correo no puede recibir nada: se cierra el pedido y la tanda sigue.
                    BITACORA.warn("recuperacion {} sin destino de correo; se vence", aprobada.id());
                    solicitudes.vencer(dsl, aprobada.id());
                    continue;
                }
                if (solicitudes.marcarEmitida(dsl, aprobada.id(), token, ahora)) {
                    emitidas++;
                }
            }
            if (emitidas > 0) {
                BITACORA.info("recuperaciones emitidas: {}", emitidas);
            }
            return emitidas;
        });
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
