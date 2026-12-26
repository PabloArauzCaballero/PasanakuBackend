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
import java.util.Optional;

/**
 * ADR-038 §5: el factor recien reinscrito entra, pero no habilita acciones con step-up hasta pasado el plazo. El rechazo dice
 * desde cuando ({@code detalle.habilitadoDesde}, ISO-8601 con zona): sin eso la persona solo puede probar a ciegas.
 */
final class EsperaTrasReinscribir {

    private EsperaTrasReinscribir() {}

    static void exigirCumplida(
            Datos datos, AccesoRepositorio accesos, Duration plazo, Instant ahora, ContextoSesion ctx) {
        OffsetDateTime desde = ahora.atOffset(ZoneOffset.UTC).minus(plazo);
        // La persona no ve sus solicitudes de recuperacion: leidas con su rol salian vacias y la espera nunca se
        // aplicaba.
        boolean enEspera = datos.conContexto(
                ctx, dsl -> Datos.comoSistema(dsl, () -> accesos.factorReinscritoDesde(dsl, ctx.usuarioId(), desde)));
        if (!enEspera) {
            return;
        }
        Optional<OffsetDateTime> reinscrito = datos.conContexto(
                ctx, dsl -> Datos.comoSistema(dsl, () -> accesos.ultimaReinscripcionDelFactor(dsl, ctx.usuarioId())));
        throw new ErrorDeNegocio(
                CodigoError.de(4, 11),
                "Tu factor se acaba de reinscribir. Esta accion se habilita pasado el plazo de seguridad.",
                reinscrito
                        .<Map<String, Object>>map(r -> Map.of(
                                "habilitadoDesde",
                                r.plus(plazo)
                                        .withOffsetSameInstant(ZoneOffset.UTC)
                                        .toString()))
                        .orElseGet(Map::of));
    }
}
