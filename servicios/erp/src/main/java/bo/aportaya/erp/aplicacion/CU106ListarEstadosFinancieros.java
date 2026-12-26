package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.infraestructura.BitacoraDeAccesos;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos.Accion;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos.Entidad;
import bo.aportaya.erp.infraestructura.EstadosFinancierosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-106 · los estados financieros ya generados, para quien los lee sin generarlos (Auditoria). Cada uno que se muestra deja
 * su rastro en la misma transaccion: por eso no es de solo lectura. Sin importes: el contenido se descarga aparte.
 */
@Service
public class CU106ListarEstadosFinancieros {

    private final Datos datos;
    private final EstadosFinancierosRepositorio estados;
    private final BitacoraDeAccesos bitacora;
    private final Reloj reloj;

    public CU106ListarEstadosFinancieros(
            Datos datos, EstadosFinancierosRepositorio estados, BitacoraDeAccesos bitacora, Reloj reloj) {
        this.datos = datos;
        this.estados = estados;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    @Transactional
    public Pagina listar(Optional<OffsetDateTime> antesDe, Optional<UUID> antesDeId, int limite, ContextoSesion ctx) {
        if (antesDe.isPresent() != antesDeId.isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(106, 7), "El cursor va entero: fecha e identificador.");
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var items = datos.conContexto(ctx, dsl -> {
            var generados = estados.generados(dsl, antesDe.orElse(null), antesDeId.orElse(null), limite);
            generados.forEach(
                    g -> bitacora.registrar(dsl, Entidad.ESTADO_FINANCIERO, g.id(), Accion.ACCESO_DATOS, ctx, ahora));
            return generados;
        });
        // Pagina llena: puede haber mas, y el cursor es la ultima fila. Pagina corta: se termino.
        var ultimo = items.size() == limite
                ? Optional.of(items.get(items.size() - 1))
                : Optional.<EstadosFinancierosRepositorio.Generado>empty();
        return new Pagina(
                items.stream().map(CU106ListarEstadosFinancieros::fila).toList(),
                ultimo.map(EstadosFinancierosRepositorio.Generado::generadoEn),
                ultimo.map(EstadosFinancierosRepositorio.Generado::id));
    }

    private static EstadoGenerado fila(EstadosFinancierosRepositorio.Generado g) {
        return new EstadoGenerado(
                g.id(), g.tipo(), g.anio(), g.mes(), g.generadoEn(), g.hashContenido(), g.provisorio());
    }

    public record EstadoGenerado(
            UUID id,
            String tipo,
            int anio,
            int mes,
            OffsetDateTime generadoEn,
            String hashContenido,
            boolean provisorio) {}

    public record Pagina(
            List<EstadoGenerado> items, Optional<OffsetDateTime> proximoAntesDe, Optional<UUID> proximoAntesDeId) {}
}
