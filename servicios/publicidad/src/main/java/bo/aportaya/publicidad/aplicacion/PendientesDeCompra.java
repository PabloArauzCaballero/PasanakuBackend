package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.aplicacion.AvisosDeCompra.Hecho;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.ComprasAMediasRepositorio;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Las compras que quedaron a medias, una por una. La que falla se posterga con una espera que crece y NO frena a las
 * demas: una sola compra que nucleo nunca acepta no puede dejar sin cobrar a los otros negocios.
 */
final class PendientesDeCompra {

    private static final Logger BITACORA = LoggerFactory.getLogger(PendientesDeCompra.class);
    /** Un dia mas que la retencion: recien ahi es seguro que nucleo ya la solto, si es que la habia hecho. */
    private static final int DIAS_DE_MARGEN = 1;

    private final CU139ComprarAAliado cu;
    private final ComprasAMediasRepositorio compras;
    private final EntregaDeCompra entrega;
    private final CierreDeCompra cierre;
    private final EsperaDeReintentos espera;
    private final AvisosDeCompra avisos;
    private final int diasDeRetencion;

    PendientesDeCompra(
            CU139ComprarAAliado cu,
            ComprasAMediasRepositorio compras,
            EntregaDeCompra entrega,
            CierreDeCompra cierre,
            EsperaDeReintentos espera,
            AvisosDeCompra avisos,
            int diasDeRetencion) {
        this.cu = cu;
        this.compras = compras;
        this.entrega = entrega;
        this.cierre = cierre;
        this.espera = espera;
        this.avisos = avisos;
        this.diasDeRetencion = diasDeRetencion;
    }

    int trabadas() {
        return cu.enTransaccion(
                sistema(),
                dsl -> compras.trabadas(dsl, espera.avisarDesde(), cu.ahora().minus(espera.avisarTras())));
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    int correr(int tope) {
        var sistema = sistema();
        OffsetDateTime ahora = cu.ahora();
        int terminadas = 0;
        for (Compra c : cu.enTransaccion(
                sistema,
                dsl -> compras.aMedias(
                        dsl, ahora, ahora.minus(espera.primera()), ahora.minus(espera.consultarTras()), tope))) {
            if (termino(c, sistema)) {
                terminadas++;
            }
        }
        return terminadas;
    }

    /** Un rechazo por regla ya dejo anotado el codigo de nucleo: no se pisa con el nuestro. */
    private static Optional<String> codigoDe(RuntimeException fallo) {
        if (fallo instanceof BilleteraNoDisponible caida) {
            return Optional.of(caida.origen());
        }
        return fallo instanceof ErrorDeNegocio ? Optional.empty() : Optional.of("INESPERADO");
    }

    private OffsetDateTime seLiberaSola(Compra c) {
        return c.creadaEn().plusDays((long) diasDeRetencion + DIAS_DE_MARGEN);
    }

    private boolean termino(Compra c, ContextoSesion sistema) {
        try {
            switch (c.estado()) {
                case "PENDIENTE_RETENCION" -> cierre.averiguar(c, seLiberaSola(c), sistema);
                case "RECHAZADA" -> cierre.revisarCerrada(c, seLiberaSola(c), sistema);
                case "RETENIDA" -> cierre.terminarCancelacion(c, sistema);
                default -> entrega.pagarSiCorresponde(c, sistema);
            }
            return true;
        } catch (RuntimeException fallo) {
            int fallidos = c.intentosDeCierre() + 1;
            Optional<String> codigo = codigoDe(fallo);
            boolean enConfirmacion = "PENDIENTE_RETENCION".equals(c.estado());
            // Alguien espera saber si compro: esa consulta no se espacia, asi el aviso y la alarma no tardan horas.
            var proximo = cu.ahora().plus(enConfirmacion ? espera.primera() : espera.despuesDe(fallidos, fallo));
            cu.enTransaccion(sistema, dsl -> {
                compras.postergar(dsl, c.id(), fallidos, proximo);
                if (enConfirmacion && fallidos == espera.avisarDesde()) {
                    avisos.decir(dsl, c, Hecho.EN_CONFIRMACION, sistema); // una vez: cuando ya cuenta como trabada
                }
                return codigo.map(k -> compras.anotarError(dsl, c.id(), k)).orElse(false);
            });
            // Solo la clase del fallo: su mensaje puede traer datos de otra capa (regla 90.2.1).
            String causa = fallo.getClass().getSimpleName();
            if (espera.hayQueAvisar(fallidos)) {
                BITACORA.error(
                        "compra {} sigue {} tras {} intentos ({}): revisarla", c.id(), c.estado(), fallidos, causa);
            } else {
                BITACORA.warn("compra {} sigue {}: intento {} ({})", c.id(), c.estado(), fallidos, causa);
            }
            return false;
        }
    }
}
