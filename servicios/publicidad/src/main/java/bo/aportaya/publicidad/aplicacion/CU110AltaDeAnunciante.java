package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.dominio.Organizadores;
import bo.aportaya.publicidad.dominio.ReferenciaDelAnunciante;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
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
 * <p>El alta del anunciante y la apertura de su cuenta van en la misma transaccion: un
 * anunciante sin cuenta no puede financiar nada, y quedaria como una fila que solo
 * sirve para confundir a quien la encuentre.
 */
@Service
public class CU110AltaDeAnunciante {

    private final Datos datos;
    private final AnuncianteRepositorio anunciantes;
    private final Organizadores organizadores;
    private final Outbox outbox;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public CU110AltaDeAnunciante(
            Datos datos,
            AnuncianteRepositorio anunciantes,
            Organizadores organizadores,
            Outbox outbox,
            Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.anunciantes = anunciantes;
        this.organizadores = organizadores;
        this.outbox = outbox;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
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
                new ReferenciaDelAnunciante(entrada.tipo(), entrada.organizadorId(), entrada.socioComercialId());

        // AP-CU110-02 · R-PUB-01. Se comprueba antes de escribir para poder decir cual
        // de las dos referencias sobra; el CHECK diria solo que la fila no vale.
        if (!referencia.esValida()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(110, 2),
                    "El tipo %s no concuerda con las referencias recibidas (%s)."
                            .formatted(entrada.tipo(), referencia.veredicto()));
        }

        // El organizador es de otro servicio: se le pregunta ANTES y FUERA de la transaccion (regla 98.1.1,
        // invariante 6, H4.S5.M3).
        if (!ReferenciaDelAnunciante.SOCIO_COMERCIAL.equals(referencia.tipo())) {
            comprobarOrganizador(referencia.organizadorId());
        }

        return transaccion.execute(estado -> datos.conContexto(ctx, dsl -> {
            comprobarSocio(dsl, referencia);

            UUID anuncianteId = anunciantes.altaDeAnunciante(
                    dsl,
                    entrada.tipo(),
                    entrada.organizadorId(),
                    entrada.socioComercialId(),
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

    /**
     * Que el organizador exista y este HABILITADO, segun su dueno ({@link Organizadores}, H4.S5.M3).
     *
     * <p>Si {@code organizador} no responde, el alta NO se hace (AP-CU110-05): «no se pudo saber» nunca se lee como
     * «esta habilitado» (falla cerrado).
     */
    private void comprobarOrganizador(UUID organizadorId) {
        var respuesta = organizadores.consultar(organizadorId);
        if (respuesta.estado() == Organizadores.Estado.NO_DISPONIBLE) {
            throw new ErrorDeNegocio(
                    CodigoError.de(110, 5),
                    "No se pudo confirmar con organizador que el organizador este habilitado: no se da de alta hasta"
                            + " poder verificarlo.");
        }
        String estado = respuesta.estado() == Organizadores.Estado.INEXISTENTE
                ? null
                : respuesta.organizador().estado();
        // AP-CU110-01: un organizador suspendido no compra visibilidad.
        if (!"HABILITADO".equals(estado)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(110, 1),
                    "El organizador esta " + (estado == null ? "inexistente" : estado) + ": no puede anunciar.");
        }
    }

    public record EntradaSocio(String razonSocial, String numeroDocumento, String rubro, String emailContacto) {}

    public record EntradaAnunciante(
            String tipo,
            UUID organizadorId,
            UUID socioComercialId,
            String razonSocialFacturacion,
            BigDecimal limiteGastoMensual,
            String moneda) {}

    public record Salida(UUID anuncianteId, UUID cuentaPublicitariaId) {}
}
