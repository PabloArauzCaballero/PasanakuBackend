package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.identidad.infraestructura.ProteccionDeVerificacionCorreo;
import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio;
import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio.Pedido;
import bo.aportaya.identidad.infraestructura.VinculoDeCorreoRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El tramo final de la recuperacion asistida: el codigo es el MISMO que el del autoservicio (tope de errores, un solo uso,
 * confirmacion atomica), pero sale al correo nuevo. Al confirmarlo, el correo nuevo pasa a ser el de la cuenta.
 */
@Component
public class CodigoDeRecuperacionAsistida {

    private final ClaveOlvidadaRepositorio codigos;
    private final RecuperacionAsistidaRepositorio pedidos;
    private final VinculoDeCorreoRepositorio correos;
    private final AccesoRepositorio accesos;
    private final ProteccionDeVerificacionCorreo proteccion;
    private final EnvioDeClaveOlvidada envio;
    private final int erroresPorDia;
    private final SecureRandom azar = new SecureRandom();

    public CodigoDeRecuperacionAsistida(
            ClaveOlvidadaRepositorio codigos,
            RecuperacionAsistidaRepositorio pedidos,
            VinculoDeCorreoRepositorio correos,
            AccesoRepositorio accesos,
            ProteccionDeVerificacionCorreo proteccion,
            EnvioDeClaveOlvidada envio,
            @Value("${aportaya.acceso.recuperacion.errores-por-dia:6}") int erroresPorDia) {
        this.codigos = codigos;
        this.pedidos = pedidos;
        this.correos = correos;
        this.accesos = accesos;
        this.proteccion = proteccion;
        this.envio = envio;
        this.erroresPorDia = erroresPorDia;
    }

    public record Emitido(
            UUID pedidoId, int vigenciaSegundos, int esperaSegundos, CU09PedirClaveOlvidada.PorEnviar porEnviar) {
        @Override
        public String toString() {
            return "Emitido[pedidoId=" + pedidoId + "]";
        }
    }

    Emitido emitir(
            DSLContext dsl, Pedido p, InvitacionesDeCuenta.Origen origen, ContextoSesion ctx, OffsetDateTime ahora) {
        accesos.serializarPorUsuario(dsl, p.usuarioId());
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
        return new Emitido(
                token,
                politica.vigenciaSegundos(),
                politica.esperaEntrePedidosSegundos(),
                new CU09PedirClaveOlvidada.PorEnviar(
                        token,
                        p.correoNuevo(),
                        codigo.toString(),
                        Duration.ofSeconds(politica.vigenciaSegundos()),
                        ctx));
    }

    void mandar(Emitido emitido) {
        envio.mandar(emitido.porEnviar());
    }

    /**
     * Dentro de la confirmacion de la clave. Si el codigo es de una recuperacion asistida, el correo nuevo queda como el de
     * la cuenta. Al quedar completada, los telefonos de antes dejan de ser conocidos hasta que vuelvan a ingresar
     * ({@code PersonaQueRecuperaRepositorio.dispositivoConocido}): uno de ellos puede ser el que se perdio.
     *
     * @return {@code false} si el pedido ya no esta en pie o el correo es ahora de otra cuenta: el codigo no sirve
     */
    boolean completar(DSLContext dsl, UUID token, UUID usuario, OffsetDateTime ahora) {
        if (!correos.esDeUnaAsistida(dsl, token)) {
            return true;
        }
        Pedido p = pedidos.delCodigo(dsl, token).orElse(null);
        if (p == null || correos.esDeOtraCuenta(dsl, p.correoNuevo(), usuario)) {
            return false;
        }
        correos.reemplazar(dsl, usuario, p.correoNuevo(), proteccion.huellaDestino(p.correoNuevo()), ahora);
        pedidos.completar(dsl, p.id(), ahora);
        return true;
    }
}
