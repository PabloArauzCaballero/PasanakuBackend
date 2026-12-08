package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRecargasRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRecargasRepositorio.Discrepancia;
import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRecargasRepositorio.Fila;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-10 · la bandeja de recargas de operacion (H4.S2.M1). El permiso ({@code RECARGA_VER}) lo exige el controlador;
 * aca se valida el cursor y el filtro, y se audita la lectura de la ficha de una persona (regla 90.2.7).
 */
@Service
public class BandejaDeRecargas {

    /** Los estados que el CHECK de {@code orden_recarga} admite: una lista cerrada, no entrada libre. */
    private static final Set<String> ESTADOS = Set.of("PENDIENTE", "ACREDITADA", "EXPIRADA", "RECHAZADA", "REVERSADA");

    private final Datos datos;
    private final BandejaDeRecargasRepositorio bandeja;
    private final Reloj reloj;

    public BandejaDeRecargas(Datos datos, BandejaDeRecargasRepositorio bandeja, Reloj reloj) {
        this.datos = datos;
        this.bandeja = bandeja;
        this.reloj = reloj;
    }

    public record Pagina(List<Fila> items, Optional<OffsetDateTime> proximoFecha, Optional<UUID> proximoId) {}

    public record Vista(Fila orden, Optional<UUID> asientoId, List<Discrepancia> discrepancias) {}

    @Transactional(readOnly = true)
    public Pagina listar(
            Optional<String> estado,
            Optional<OffsetDateTime> despuesDeFecha,
            Optional<UUID> despuesDeId,
            int limite,
            ContextoSesion ctx) {
        if (despuesDeFecha.isPresent() != despuesDeId.isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(10, 10),
                    "El cursor de la bandeja va completo: despuesDeFecha y despuesDeId juntos.");
        }
        estado.ifPresent(e -> {
            if (!ESTADOS.contains(e)) {
                throw new ErrorDeNegocio(CodigoError.de(10, 10), "Ese estado de recarga no existe.");
            }
        });
        var items = datos.conContexto(ctx, dsl -> bandeja.listar(dsl, estado, despuesDeFecha, despuesDeId, limite));
        // Pagina llena => puede haber mas: el cursor es la ultima fila. Pagina corta => se termino.
        Optional<Fila> ultima = items.size() == limite ? Optional.of(items.get(items.size() - 1)) : Optional.empty();
        return new Pagina(items, ultima.map(Fila::solicitadaEn), ultima.map(Fila::id));
    }

    @Transactional
    public Vista ficha(UUID ordenId, String ip, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var ficha =
                    bandeja.ficha(dsl, ordenId).orElseThrow(() -> new ConsultarRecarga.RecargaNoEncontrada(ordenId));
            bandeja.registrarLectura(dsl, ctx.usuarioId(), ficha.titularId(), ordenId, ip, ahora);
            return new Vista(ficha.fila(), ficha.asientoId(), bandeja.discrepanciasDe(dsl, ordenId));
        });
    }
}
