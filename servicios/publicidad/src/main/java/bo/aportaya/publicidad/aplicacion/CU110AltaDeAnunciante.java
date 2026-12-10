package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.dominio.ReferenciaDelAnunciante;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.socios.dominio.CreadoresDeGrupo;
import bo.aportaya.publicidad.socios.dominio.KycDeIdentidad;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-110 · Dar de alta un anunciante y su cuenta publicitaria.
 *
 * <p>Un anunciante es un organizador de la plataforma o un negocio de afuera, **nunca
 * los dos y nunca ninguno** (R-PUB-01). La regla la sostiene
 * {@code ck_anunciante_tipo_exclusivo}; aca se comprueba antes para poder explicarla,
 * porque un CHECK violado le llega al anunciante como un error sin nombre.
 *
 * <p>D25 (Pablo, 2026-12-10): publicidad ya NO le pregunta a {@code organizador} si el organizador esta habilitado —la
 * habilitacion profesional se retiro— y un anunciante se vincula a un usuario con rol ANUNCIANTE ({@code usuarioId} (columna {@code usuario_dueno_id}),
 * decision B): ese usuario opera SOLO sus campanas y piezas ({@link PropiedadDeAnunciante}). Sin {@code usuarioId} (columna {@code usuario_dueno_id}) el
 * anunciante no tiene duenio y solo lo opera backoffice.
 *
 * <p>El alta del anunciante y la apertura de su cuenta van en la misma transaccion: un
 * anunciante sin cuenta no puede financiar nada, y quedaria como una fila que solo
 * sirve para confundir a quien la encuentre.
 */
@Service
public class CU110AltaDeAnunciante {

    private final Datos datos;
    private final AnuncianteRepositorio anunciantes;
    private final Outbox outbox;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;
    private final KycDeIdentidad kyc;
    private final CreadoresDeGrupo creadores;

    public CU110AltaDeAnunciante(
            Datos datos,
            AnuncianteRepositorio anunciantes,
            Outbox outbox,
            Reloj reloj,
            PlatformTransactionManager transacciones,
            KycDeIdentidad kyc,
            CreadoresDeGrupo creadores) {
        this.datos = datos;
        this.anunciantes = anunciantes;
        this.outbox = outbox;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
        this.kyc = kyc;
        this.creadores = creadores;
    }

    /** Postula un negocio externo. Queda POSTULADO hasta que Operaciones lo verifique. */
    @Transactional
    public UUID postularSocio(EntradaSocio entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var existente = anunciantes.socioPorDocumento(dsl, entrada.numeroDocumento());
            if (existente.isPresent()) {
                // El reintento es inocuo: devuelve el que hay. Dos socios con el mismo
                // documento serian dos deudores por la misma publicidad.
                return UUID.fromString(existente.get());
            }
            UUID id = anunciantes.altaDeSocio(
                    dsl,
                    entrada.razonSocial(),
                    entrada.numeroDocumento(),
                    entrada.rubro(),
                    entrada.emailContacto(),
                    ahora);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "publicidad.socio_comercial_postulado",
                            "socio_comercial",
                            id,
                            // El documento del socio no viaja a los consumidores (90.2.1): se publica su id.
                            Map.of("socioId", id.toString()),
                            UUID.fromString(ctx.traza().id())));
            return id;
        });
    }

    /** El estado del socio, si existe: solo lectura, sin documento ni correo. */
    @Transactional(readOnly = true)
    public java.util.Optional<String> estadoDelSocio(UUID socioId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> anunciantes.socio(dsl, socioId).map(socio -> socio.estado()));
    }

    /** Operaciones verifica al socio: recien ahi puede ser anunciante. */
    @Transactional
    public boolean verificarSocio(UUID socioId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var socio = anunciantes
                    .socio(dsl, socioId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(110, 3), "Ese socio comercial no existe."));
            if (!"POSTULADO".equals(socio.estado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(110, 3),
                        "El socio comercial esta " + socio.estado() + ": la verificacion es del alta.");
            }
            boolean verificado = anunciantes.verificarSocio(dsl, socioId, ctx.usuarioId());
            if (verificado) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "publicidad.socio_comercial_verificado",
                                "socio_comercial",
                                socioId,
                                Map.of("verificadoPor", ctx.usuarioId().toString()),
                                UUID.fromString(ctx.traza().id())));
            }
            return verificado;
        });
    }

    public Salida darDeAlta(EntradaAnunciante entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var referencia =
                new ReferenciaDelAnunciante(entrada.tipo(), entrada.usuarioCreadorId(), entrada.socioComercialId());

        // AP-CU110-02 · R-PUB-01. Se comprueba antes de escribir para poder decir cual
        // de las dos referencias sobra; el CHECK diria solo que la fila no vale.
        if (!referencia.esValida()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(110, 2),
                    "El tipo %s no concuerda con las referencias recibidas (%s)."
                            .formatted(entrada.tipo(), referencia.veredicto()));
        }

        comprobarCreador(referencia);

        return transaccion.execute(estado -> datos.conContexto(ctx, dsl -> {
            comprobarSocio(dsl, referencia);

            UUID anuncianteId = anunciantes.altaDeAnunciante(
                    dsl,
                    entrada.tipo(),
                    entrada.usuarioCreadorId(),
                    entrada.socioComercialId(),
                    entrada.usuarioId(),
                    entrada.razonSocialFacturacion(),
                    ahora);
            UUID cuentaId =
                    anunciantes.abrirCuenta(dsl, anuncianteId, entrada.limiteGastoMensual(), entrada.moneda(), ahora);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "publicidad.anunciante_creado",
                            "anunciante",
                            anuncianteId,
                            Map.of(
                                    "tipo", entrada.tipo(),
                                    "cuentaPublicitariaId", cuentaId.toString()),
                            UUID.fromString(ctx.traza().id())));

            return new Salida(anuncianteId, cuentaId);
        }));
    }

    /**
     * S2 (D25): el anunciante tipo ORGANIZADOR es el usuario CREADOR de un grupo con KYC aprobado. Lo sabe
     * {@code grupos} (creo un grupo) e {@code identidad} (nivel de KYC), y se pregunta ANTES de abrir la transaccion
     * del alta: una llamada de red no se hace con una transaccion abierta. Falla cerrado: si alguno no contesta,
     * AP-CU110-05, no un alta a ciegas.
     */
    private void comprobarCreador(ReferenciaDelAnunciante referencia) {
        if (!ReferenciaDelAnunciante.ORGANIZADOR.equals(referencia.tipo())) {
            return;
        }
        UUID creador = referencia.usuarioCreadorId();
        var nivel = kyc.nivelDe(creador);
        if (nivel.desenlace() == KycDeIdentidad.Desenlace.NO_DISPONIBLE) {
            throw new ErrorDeNegocio(
                    CodigoError.de(110, 5), "No se pudo comprobar el KYC de la persona: reintenta en un momento.");
        }
        if (nivel.desenlace() == KycDeIdentidad.Desenlace.INEXISTENTE || "NINGUNO".equals(nivel.nivel())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(110, 1), "La persona citada no tiene KYC aprobado: todavia no puede anunciar.");
        }
        switch (creadores.creoUnGrupo(creador)) {
            case CREO -> {}
            case NO_CREO ->
                throw new ErrorDeNegocio(
                        CodigoError.de(110, 1),
                        "La persona citada no creo ningun grupo: no puede anunciar como creador.");
            case SIN_RESPUESTA ->
                throw new ErrorDeNegocio(
                        CodigoError.de(110, 5),
                        "No se pudo comprobar si la persona creo un grupo: reintenta en un momento.");
        }
    }

    /**
     * Que el socio comercial exista y este ACTIVO: es de este esquema y se comprueba en la transaccion del alta.
     */
    private void comprobarSocio(DSLContext dsl, ReferenciaDelAnunciante referencia) {
        if (!ReferenciaDelAnunciante.SOCIO_COMERCIAL.equals(referencia.tipo())) {
            return;
        }
        var socio = anunciantes
                .socio(dsl, referencia.socioComercialId())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(110, 3), "Ese socio comercial no existe."));
        // AP-CU110-03: sin verificar, no hay anunciante.
        if (!"ACTIVO".equals(socio.estado())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(110, 3),
                    "El socio comercial esta " + socio.estado() + ": todavia no puede anunciar.");
        }
    }

    public record EntradaSocio(String razonSocial, String numeroDocumento, String rubro, String emailContacto) {}

    public record EntradaAnunciante(
            String tipo,
            UUID usuarioCreadorId,
            UUID socioComercialId,
            UUID usuarioId,
            String razonSocialFacturacion,
            BigDecimal limiteGastoMensual,
            String moneda) {}

    public record Salida(UUID anuncianteId, UUID cuentaPublicitariaId) {}
}
