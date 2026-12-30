package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.identidad.infraestructura.CupoDeCorreosEnBase;
import bo.aportaya.identidad.infraestructura.ProteccionDeVerificacionCorreo;
import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio;
import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio.Pedido;
import bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio;
import bo.aportaya.identidad.infraestructura.VinculoDeCorreoRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El tramo final de la recuperacion asistida: el codigo es el MISMO que el del autoservicio (tope de errores, un solo uso,
 * confirmacion atomica), pero sale al correo nuevo. Al confirmarlo, el correo nuevo pasa a ser el de la cuenta.
 */
@Component
public class CodigoDeRecuperacionAsistida {

    private static final Logger LOG = LoggerFactory.getLogger(CodigoDeRecuperacionAsistida.class);

    private final ClaveOlvidadaRepositorio codigos;
    private final RecuperacionAsistidaRepositorio pedidos;
    private final VinculoDeCorreoRepositorio correos;
    private final CierreDeRecuperacionesRepositorio cierres;
    private final RetencionPorRecuperacionRepositorio retencion;
    private final AccesoRepositorio accesos;
    private final ProteccionDeVerificacionCorreo proteccion;
    private final EnvioDeClaveOlvidada envio;
    private final CupoDeCorreosEnBase cupo;
    private final int erroresPorDia;
    private final SecureRandom azar = new SecureRandom();

    public CodigoDeRecuperacionAsistida(
            ClaveOlvidadaRepositorio codigos,
            RecuperacionAsistidaRepositorio pedidos,
            VinculoDeCorreoRepositorio correos,
            CierreDeRecuperacionesRepositorio cierres,
            RetencionPorRecuperacionRepositorio retencion,
            AccesoRepositorio accesos,
            ProteccionDeVerificacionCorreo proteccion,
            EnvioDeClaveOlvidada envio,
            CupoDeCorreosEnBase cupo,
            @Value("${aportaya.acceso.recuperacion.errores-por-dia:6}") int erroresPorDia) {
        this.codigos = codigos;
        this.pedidos = pedidos;
        this.correos = correos;
        this.cierres = cierres;
        this.retencion = retencion;
        this.accesos = accesos;
        this.proteccion = proteccion;
        this.envio = envio;
        this.cupo = cupo;
        this.erroresPorDia = erroresPorDia;
    }

    public record Emitido(
            UUID pedidoId, int vigenciaSegundos, int esperaSegundos, CU09PedirClaveOlvidada.PorEnviar porEnviar) {
        @Override
        public String toString() {
            return "Emitido[pedidoId=" + pedidoId + "]";
        }
    }

    void serializar(DSLContext dsl, Pedido p) {
        if (p.usuarioId() == null) {
            throw CU09RecuperarConAyuda.pedidoInvalido();
        }
        accesos.serializarPorUsuario(dsl, p.usuarioId());
    }

    /** Como quedo el cierre: si el codigo sirve y, si cambio, a que correo anterior hay que avisarle y con que lugar. */
    record Cierre(boolean sirve, Optional<String> correoAnterior, UUID reserva) {
        static final Cierre SIN_CAMBIOS = new Cierre(true, Optional.empty(), null);
        static final Cierre NO_SIRVE = new Cierre(false, Optional.empty(), null);

        @Override
        public String toString() {
            return "Cierre[sirve=" + sirve + "]";
        }
    }

    Emitido emitir(
            DSLContext dsl, Pedido p, InvitacionesDeCuenta.Origen origen, ContextoSesion ctx, OffsetDateTime ahora) {
        var politica = codigos.politica(dsl, ahora);
        if (!codigos.hayCupo(dsl, p.usuarioId(), politica, ahora)
                || codigos.erroresDelDia(dsl, p.usuarioId(), ahora) >= erroresPorDia) {
            throw CU09RecuperarConAyuda.pedidoInvalido();
        }
        UUID token = UUID.randomUUID();
        StringBuilder codigo = new StringBuilder(politica.digitos());
        for (int i = 0; i < politica.digitos(); i++) {
            codigo.append(azar.nextInt(10));
        }
        codigos.emitir(
                dsl,
                new ClaveOlvidadaRepositorio.Nuevo(
                        token,
                        p.usuarioId(),
                        null,
                        codigo.toString(),
                        p.correoNuevo(),
                        origen.ip(),
                        origen.agente(),
                        UUID.fromString(origen.traza().id())),
                politica,
                ahora);
        codigos.invalidarAnteriores(dsl, p.usuarioId(), token, ahora);
        if (!pedidos.ligarCodigo(dsl, p.id(), token, ahora)) {
            throw CU09RecuperarConAyuda.pedidoInvalido();
        }
        // Condicion 158: sin lugar en la casilla compartida no se manda, y la transaccion entera se deshace.
        var lugar = cupo.pedir(dsl, Parte.RECUPERACION, p.usuarioId(), null);
        if (!lugar.hay()) {
            throw new ErrorDeNegocio(
                    CodigoDeConfirmacion.SIN_CODIGO,
                    "Ahora no podemos mandarte el codigo. Proba de nuevo mas tarde.",
                    Map.of("desde", lugar.desde().toString()));
        }
        return new Emitido(
                token,
                politica.vigenciaSegundos(),
                politica.esperaEntrePedidosSegundos(),
                new CU09PedirClaveOlvidada.PorEnviar(
                        token,
                        p.correoNuevo(),
                        codigo.toString(),
                        Duration.ofSeconds(politica.vigenciaSegundos()),
                        lugar.reserva(),
                        ctx));
    }

    /** Al correo de antes, fuera de la respuesta: es quien puede no haber sido (NIST SP 800-63B-4 §4.6). */
    void avisarAlAnterior(Cierre cierre) {
        cierre.correoAnterior().ifPresent(anterior -> envio.avisarCorreoReemplazado(anterior, cierre.reserva()));
    }

    void mandar(Emitido emitido) {
        envio.mandar(emitido.porEnviar());
    }

    /**
     * Dentro de la confirmacion de la clave. Si el codigo es de una recuperacion asistida, el correo nuevo queda como el de
     * la cuenta. Al quedar completada, los telefonos de antes dejan de ser conocidos hasta que vuelvan a ingresar
     * ({@code PersonaQueRecuperaRepositorio.dispositivoConocido}): uno de ellos puede ser el que se perdio.
     *
     * <p>Si declaro que perdio tambien el autenticador, el anterior deja de servir: lo vieron las dos personas que firmaron.
     * Enrolar uno nuevo espera el mismo plazo que sacar plata.
     *
     * @return que no sirve si el pedido ya no esta en pie o el correo es ahora de otra cuenta
     */
    Cierre completar(DSLContext dsl, UUID token, UUID usuario, OffsetDateTime ahora) {
        if (!correos.esDeUnaAsistida(dsl, token)) {
            return Cierre.SIN_CAMBIOS;
        }
        Pedido p = pedidos.delCodigo(dsl, token).orElse(null);
        if (p == null || correos.esDeOtraCuenta(dsl, p.correoNuevo(), usuario)) {
            return Cierre.NO_SIRVE;
        }
        var anterior = correos.actual(dsl, usuario);
        correos.reemplazar(dsl, usuario, p.correoNuevo(), proteccion.huellaDestino(p.correoNuevo()), ahora);
        if (p.perdioAutenticador()) {
            correos.quitarAutenticador(dsl, usuario);
        }
        pedidos.completar(dsl, p.id(), ahora);
        cierres.cerrarLosDemas(dsl, usuario, p.id());
        retencion.cerrarTerminadas(dsl, ahora);
        return conLugarParaAvisar(dsl, usuario, anterior);
    }

    /** El aviso al correo de antes tambien gasta de la casilla compartida (condicion 158). */
    private Cierre conLugarParaAvisar(DSLContext dsl, UUID usuario, Optional<String> anterior) {
        if (anterior.isEmpty()) {
            return Cierre.SIN_CAMBIOS;
        }
        var lugar = cupo.pedir(dsl, Parte.RECUPERACION, usuario, null);
        if (!lugar.hay()) {
            LOG.warn(
                    "recuperacion asistida: sin lugar en el cupo ({}) para el aviso al correo anterior",
                    lugar.motivo());
            return Cierre.SIN_CAMBIOS;
        }
        return new Cierre(true, anterior, lugar.reserva());
    }
}
