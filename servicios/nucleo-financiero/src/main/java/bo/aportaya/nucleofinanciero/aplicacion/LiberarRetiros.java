package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.RetiroPendiente.Liberacion;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio.Firmado;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-149 (condicion 133) · los retiros de negocio pedidos antes de encender el despacho no salen solos: Tesoreria los libera, de
 * a uno o en lote, con dos personas. Liberar no paga: el despacho los toma despues, con enfriamiento, encaje y freno.
 *
 * <p>Quien pidio el retiro no puede ser ninguna de las dos. El lote es todo o nada, y repetir la misma firma no cambia nada.
 */
@Service
public class LiberarRetiros {

    private static final CodigoError NO_SE_PUEDE = CodigoError.de(11, 23);
    private static final CodigoError OTRA_PERSONA = CodigoError.de(11, 24);

    private final Datos datos;
    private final RetirosPendientesRepositorio retiros;
    private final BanderaDeRetirosDeSocio negocios;

    public LiberarRetiros(Datos datos, RetirosPendientesRepositorio retiros, BanderaDeRetirosDeSocio negocios) {
        this.datos = datos;
        this.retiros = retiros;
        this.negocios = negocios;
    }

    /** La primera firma. @return cuantos quedaron propuestos ahora; los que ya lo estaban no cuentan. */
    @Transactional
    public int proponer(List<UUID> ordenes, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    int nuevos = 0;
                    for (Firmado f : esperando(retiros.bloquear(dsl, ordenes), ordenes)) {
                        exigirQueNoLoPidio(f, ctx);
                        nuevos += f.retiro().liberacionPropuesta()
                                ? 0
                                : retiros.proponer(dsl, f.retiro().ordenId(), ctx.usuarioId());
                    }
                    return nuevos;
                }));
    }

    /** La segunda, de otra persona. @return cuantos quedaron liberados ahora. */
    @Transactional
    public int autorizar(List<UUID> ordenes, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var filas = esperando(retiros.bloquear(dsl, ordenes), ordenes);
                    int nuevos = 0;
                    for (Firmado f : filas) {
                        UUID primera = f.propuestaPor()
                                .orElseThrow(() -> new ErrorDeNegocio(
                                        NO_SE_PUEDE, "Falta que otra persona proponga la liberacion."));
                        if (primera.equals(ctx.usuarioId())) {
                            throw new ErrorDeNegocio(OTRA_PERSONA, "La segunda firma tiene que ser de otra persona.");
                        }
                        exigirQueNoLoPidio(f, ctx);
                        nuevos += f.retiro().liberado()
                                ? 0
                                : retiros.liberar(dsl, f.retiro().ordenId(), ctx.usuarioId());
                    }
                    return nuevos;
                }));
    }

    /**
     * Dentro de la transaccion que pone la orden en camino: la que espera firmas no sale, la llame quien la llame. La lista del
     * despacho ya no la trae; esto cubre cualquier otro camino.
     */
    void exigirLiberado(DSLContext dsl, UUID orden) {
        boolean espera = Datos.comoSistema(dsl, () -> retiros.bloquear(dsl, List.of(orden))).stream()
                .map(f -> f.retiro().liberacion(negocios.salenDesde()))
                .anyMatch(l -> l == Liberacion.FALTA_PROPONER || l == Liberacion.PROPUESTA);
        if (espera) {
            throw new ErrorDeNegocio(NO_SE_PUEDE, "Este retiro espera que Tesoreria lo libere.");
        }
    }

    private static void exigirQueNoLoPidio(Firmado f, ContextoSesion ctx) {
        if (f.pedidoPor().filter(ctx.usuarioId()::equals).isPresent()) {
            throw new ErrorDeNegocio(OTRA_PERSONA, "Quien pidio el retiro no puede firmar su liberacion.");
        }
    }

    private List<Firmado> esperando(List<Firmado> filas, List<UUID> pedidas) {
        boolean todas = filas.size() == pedidas.stream().distinct().count()
                && filas.stream()
                        .allMatch(f -> f.retiro().liberacion(negocios.salenDesde()) != Liberacion.NO_HACE_FALTA);
        if (!todas) {
            throw new ErrorDeNegocio(
                    NO_SE_PUEDE,
                    "Alguno de esos retiros no espera una liberacion. Actualiza la lista y volve a elegirlos.");
        }
        return filas;
    }
}
