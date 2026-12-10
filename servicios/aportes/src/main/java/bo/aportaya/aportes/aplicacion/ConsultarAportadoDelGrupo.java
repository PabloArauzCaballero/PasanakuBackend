package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.RecaudoDiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo APORTADO por cada participante de un grupo (CU-67 de {@code garantia}, dec8, decision de Pablo 2026-12-10).
 * Garantia no lee este esquema (regla 98.1.1): pregunta y recibe cifras.
 *
 * <p>«Aportado» = aportes cobrados y confirmados, SIN recargos ni cobertura del fondo (D24): ver
 * {@link RecaudoDiarioRepositorio#aportadoPorParticipante}. Solo la identidad de servicio {@code SERVICIO_GARANTIA} (o
 * el propio backend): la ruta lo exige con {@code @Permiso} y esta clase lo repite por el rol del contexto (AP-CU67-21).
 */
@Service
public class ConsultarAportadoDelGrupo {

    static final String SERVICIO_GARANTIA = "SERVICIO_GARANTIA";

    private final Datos datos;
    private final RecaudoDiarioRepositorio recaudos;

    public ConsultarAportadoDelGrupo(Datos datos, RecaudoDiarioRepositorio recaudos) {
        this.datos = datos;
        this.recaudos = recaudos;
    }

    @Transactional(readOnly = true)
    public List<EnUnaMoneda> de(UUID grupoId, ContextoSesion ctx) {
        if (!ctx.esSistema() && !SERVICIO_GARANTIA.equals(ctx.rol())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(67, 21), "Esta operacion solo la ejecuta el servicio " + SERVICIO_GARANTIA + ".");
        }
        var filas = datos.conContexto(ctx, dsl -> recaudos.aportadoPorParticipante(dsl, grupoId));
        var porMoneda = new java.util.TreeMap<String, List<DeUnParticipante>>();
        for (var f : filas) {
            porMoneda.computeIfAbsent(f.moneda(), m -> new java.util.ArrayList<>()).add(f);
        }
        return porMoneda.entrySet().stream()
                .map(e -> new EnUnaMoneda(
                        e.getKey(),
                        e.getValue().stream()
                                .map(DeUnParticipante::aportado)
                                .reduce(BigDecimal.ZERO, BigDecimal::add),
                        List.copyOf(e.getValue())))
                .toList();
    }

    public record EnUnaMoneda(String moneda, BigDecimal total, List<DeUnParticipante> porParticipante) {}

    public record DeUnParticipante(String moneda, UUID participanteId, BigDecimal aportado) {}
}
