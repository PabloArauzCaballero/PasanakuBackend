package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;

/**
 * CU-09 §5 · recuperar la clave y vaciar la cuenta en el mismo rato es el fraude mas comun: durante el plazo no se firma
 * el segundo factor de lo que saca plata de la persona. Todo retiro lo exige, asi que frenarlo aca frena el retiro.
 *
 * <p>Pagar (una cuota, un QR, una compra) sigue disponible: frenar la cuota haria caer en mora a quien solo olvido su
 * clave. El rechazo dice desde cuando ({@code detalle.habilitadoDesde}).
 */
final class EsperaTrasRecuperarClave {

    static final Set<String> FRENADOS = Set.of("RETIRO", "CAMBIO_CUENTA", "TRANSFERENCIA");

    private EsperaTrasRecuperarClave() {}

    static void exigirCumplida(
            Datos datos,
            AccesoRepositorio accesos,
            String proposito,
            Duration plazo,
            Instant ahora,
            ContextoSesion ctx) {
        if (!FRENADOS.contains(proposito)) {
            return;
        }
        OffsetDateTime desde = ahora.atOffset(ZoneOffset.UTC).minus(plazo);
        // Como sistema: la decision no puede depender de lo que la persona alcanza a ver de sus propios codigos.
        var recuperada = datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(
                        dsl, () -> accesos.ultimaRecuperacionDeClaveDesde(dsl, ctx.usuarioId(), desde)));
        if (recuperada.isEmpty()) {
            return;
        }
        String habilitado = recuperada
                .get()
                .plus(plazo)
                .withOffsetSameInstant(ZoneOffset.UTC)
                .toString();
        throw new ErrorDeNegocio(
                CodigoError.de(9, 13),
                "Cambiaste tu clave hace poco. Por seguridad, sacar plata de tu cuenta se habilita pasado el plazo.",
                Map.of("habilitadoDesde", habilitado));
    }
}
