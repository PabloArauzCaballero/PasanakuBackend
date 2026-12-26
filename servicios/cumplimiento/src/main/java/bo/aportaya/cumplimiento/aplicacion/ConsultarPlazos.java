package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Situacion;
import bo.aportaya.cumplimiento.infraestructura.PlazosRepositorio;
import bo.aportaya.cumplimiento.infraestructura.PlazosRepositorio.Cursor;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-06 · lo que Cumplimiento tiene que hacer con fecha: lo vencido y lo que vence pronto (R-UIF-24). Solo mira: vencer no limita
 * una cuenta, no abre un expediente ni cambia ningun estado.
 */
@Service
public class ConsultarPlazos {

    private final Datos datos;
    private final PlazosRepositorio plazos;
    private final Reloj reloj;

    public ConsultarPlazos(Datos datos, PlazosRepositorio plazos, Reloj reloj) {
        this.datos = datos;
        this.plazos = plazos;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Pagina pagina(
            Optional<OffsetDateTime> despuesDe, Optional<UUID> despuesDeId, int limite, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var items = plazos.pagina(dsl, ahora, despuesDeId.map(id -> new Cursor(despuesDe, id)), limite);
            var proximo = items.size() == limite ? Optional.of(items.getLast()) : Optional.<PlazoDeCumplimiento>empty();
            return new Pagina(items, plazos.totales(dsl, ahora), proximo);
        });
    }

    /** @param ultimo desde donde sigue la pagina siguiente, si puede haber otra */
    public record Pagina(
            List<PlazoDeCumplimiento> items, Map<Situacion, Integer> totales, Optional<PlazoDeCumplimiento> ultimo) {}
}
