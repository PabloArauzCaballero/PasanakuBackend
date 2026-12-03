package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.LecturaDeRetiro;
import bo.aportaya.nucleofinanciero.infraestructura.LecturaDeRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-11 · La orden de retiro por id, para la segunda firma (EJEC10, UX-P-01/R4-02): reemplaza el recorrer la bandeja
 * pagina por pagina, que afirmaba «no esta esperando» mas alla de 1000 ordenes. El permiso lo exige la pagina
 * (RETIRO_APROBAR o AUDITORIA_LEER); aca se audita la lectura (regla 90.2.7) en la misma transaccion.
 */
@Service
public class ConsultarRetiro {

    private final Datos datos;
    private final LecturaDeRetiroRepositorio lecturas;
    private final Reloj reloj;

    public ConsultarRetiro(Datos datos, LecturaDeRetiroRepositorio lecturas, Reloj reloj) {
        this.datos = datos;
        this.lecturas = lecturas;
        this.reloj = reloj;
    }

    public record Vista(LecturaDeRetiro orden, boolean enfriamientoVigente, boolean puedeDecidir) {}

    /** @param puedeAprobar si la sesion tiene RETIRO_APROBAR (R10-11: Auditoria lee pero no decide). */
    @Transactional
    public Vista ver(UUID ordenId, boolean puedeAprobar, String ip, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var orden = lecturas.leer(dsl, ordenId).orElseThrow(() -> new RetiroNoEncontrado(ordenId));
            lecturas.registrarLectura(dsl, ctx.usuarioId(), orden.titularId(), ordenId, ip, ahora);
            boolean vigente = orden.destinoBloqueadoHasta() != null && ahora.isBefore(orden.destinoBloqueadoHasta());
            boolean puedeDecidir = puedeAprobar
                    && "EN_REVISION".equals(orden.estado())
                    && !ctx.usuarioId().equals(orden.solicitadaPor());
            return new Vista(orden, vigente, puedeDecidir);
        });
    }

    /** AP-CU11-16 · 404. Tambien cuando la politica de fila no la deja ver: no se distingue «no existe» de «no es tuya». */
    public static class RetiroNoEncontrado extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public RetiroNoEncontrado(UUID ordenId) {
            super(CodigoError.de(11, 16), "Esa orden de retiro no existe.");
        }
    }
}
