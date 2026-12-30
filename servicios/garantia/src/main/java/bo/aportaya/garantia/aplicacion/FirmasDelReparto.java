package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.RepartosPorFirmarRepositorio;
import bo.aportaya.garantia.infraestructura.RepartosPorFirmarRepositorio.Reparto;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-29 · repartir los recargos que sobraron pide dos personas (R-GAR-33): una prepara y otra autoriza. El sistema anota lo
 * pendiente cuando el grupo ya termino, asi que ninguna de las dos afirma que termino ni dice cuanto es.
 */
@Service
public class FirmasDelReparto {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f9");

    private final Datos datos;
    private final CU29DevolverFondo devolver;
    private final RepartoDeRecargosSobrantes recargos;
    private final Reloj reloj;
    private final RepartosPorFirmarRepositorio repartos = new RepartosPorFirmarRepositorio();
    private final FondoRepositorio fondos = new FondoRepositorio();

    private final ObjectProvider<CierreDelCicloDelFondo> cierre;

    public FirmasDelReparto(
            Datos datos,
            CU29DevolverFondo devolver,
            RepartoDeRecargosSobrantes recargos,
            Reloj reloj,
            ObjectProvider<CierreDelCicloDelFondo> cierre) {
        this.cierre = cierre;
        this.datos = datos;
        this.devolver = devolver;
        this.recargos = recargos;
        this.reloj = reloj;
    }

    @Transactional
    public BigDecimal preparar(UUID grupoId, ContextoSesion ctx) {
        exigirEncendido();
        return datos.conContexto(ctx, dsl -> {
            var reparto = pendiente(dsl, grupoId);
            repartos.preparar(dsl, reparto.fondoId(), ctx.usuarioId(), ahora());
            return pendiente(dsl, grupoId).monto();
        });
    }

    /**
     * Con la segunda firma se reparte en la misma transaccion: si algo falla, la firma tampoco queda. Si el sobrante
     * cambio desde que se preparo, vuelve {@code enEsperaDeFirmas}: <b>no se lanza</b>, para que quede anotada la cifra
     * nueva (sin firmas) y se pueda preparar otra vez.
     */
    @Transactional
    public CU29DevolverFondo.SalidaDevolucion autorizar(UUID grupoId, ContextoSesion ctx) {
        exigirEncendido();
        int deudasVivas = datos.conContexto(ctx, dsl -> {
            var reparto = pendiente(dsl, grupoId);
            if (reparto.preparadoPor() == null) {
                throw noSePuede("Todavia nadie preparo ese reparto.");
            }
            if (reparto.preparadoPor().equals(ctx.usuarioId())) {
                throw noSePuede("Quien lo preparo no lo autoriza.");
            }
            repartos.autorizar(dsl, reparto.fondoId(), ctx.usuarioId(), ahora());
            // Como sistema: con la vista de la persona, RLS podria ocultar una deuda viva.
            return Datos.comoSistema(dsl, () -> new DeudaRepositorio().contarVivasDelGrupo(dsl, grupoId));
        });
        var sistema = ContextoSesion.deSistema(PROCESO, ctx.traza());
        var delCiclo = cierre.getIfAvailable();
        if (delCiclo == null) {
            return devolver.devolver(new CU29DevolverFondo.EntradaDevolucion(grupoId, true, deudasVivas), sistema);
        }
        // Con el cierre del ciclo presente, el reparto es parte del cierre (castigo incluido), no la devolucion suelta.
        var fondo =
                datos.conContexto(sistema, dsl -> fondos.delGrupo(dsl, grupoId).orElseThrow());
        var salida = delCiclo.cerrar(
                grupoId, fondo.moneda(), true, UUID.fromString(ctx.traza().id()));
        boolean espera = salida.resultado() == CierreDelCicloDelFondo.Resultado.ESPERA_FIRMAS;
        var cero = Dinero.cero(fondo.moneda());
        return new CU29DevolverFondo.SalidaDevolucion(
                fondo.id(), fondo.totalAportado(), espera ? cero : fondo.saldoDisponible(), cero, List.of(), espera);
    }

    private Reparto pendiente(DSLContext dsl, UUID grupoId) {
        return repartos.delGrupo(dsl, grupoId)
                .filter(r -> r.autorizadoPor() == null)
                .orElseThrow(() -> noSePuede("Ese grupo no tiene un reparto esperando firma."));
    }

    private void exigirEncendido() {
        if (!recargos.habilitado()) {
            throw noSePuede("El reparto de recargos sobrantes esta apagado.");
        }
    }

    private static ErrorDeNegocio noSePuede(String motivo) {
        return new ErrorDeNegocio(CodigoError.de(29, 8), motivo);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
