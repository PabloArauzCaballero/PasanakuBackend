package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRecargasRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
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
    private final CuentaBilleteraRepositorio cuentas;
    private final Reloj reloj;

    public BandejaDeRecargas(
            Datos datos, BandejaDeRecargasRepositorio bandeja, CuentaBilleteraRepositorio cuentas, Reloj reloj) {
        this.datos = datos;
        this.bandeja = bandeja;
        this.cuentas = cuentas;
        this.reloj = reloj;
    }

    /** Una fila, en terminos del caso de uso: la web no ve el registro del repositorio. Sin datos de la persona. */
    public record Fila(
            UUID id,
            UUID cuentaId,
            String estado,
            String medio,
            Dinero bruto,
            Dinero acreditara,
            OffsetDateTime solicitadaEn,
            OffsetDateTime expiraEn,
            Optional<OffsetDateTime> acreditadaEn) {}

    public record Discrepancia(String tipo, OffsetDateTime detectadaEn) {}

    private static Fila fila(BandejaDeRecargasRepositorio.Fila f) {
        return new Fila(
                f.id(),
                f.cuentaId(),
                f.estado(),
                f.medio(),
                f.bruto(),
                f.acreditara(),
                f.solicitadaEn(),
                f.expiraEn(),
                f.acreditadaEn());
    }

    public record Pagina(List<Fila> items, Optional<OffsetDateTime> proximoFecha, Optional<UUID> proximoId) {}

    /** Una linea del asiento tal como esta en el mayor. */
    public record Linea(String cuenta, Dinero debe, Dinero haber) {}

    public record Vista(Fila orden, Optional<UUID> asientoId, List<Linea> lineas, List<Discrepancia> discrepancias) {}

    /**
     * D9 (H7.S5.M2 fila 6): la bandeja lista ordenes de varias personas; deja UNA fila de rastro por titular listado,
     * en la misma transaccion (por eso ya no es de solo lectura). Sin origen no se lee.
     */
    @Transactional
    public Pagina listar(
            Optional<String> estado,
            Optional<OffsetDateTime> despuesDeFecha,
            Optional<UUID> despuesDeId,
            int limite,
            ContextoSesion ctx,
            String ipOrigen) {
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
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var items = datos
                .conContexto(ctx, dsl -> {
                    var leidas = bandeja.listar(dsl, estado, despuesDeFecha, despuesDeId, limite);
                    cuentas.titularesDe(
                                    dsl, leidas.stream().map(f -> f.cuentaId()).toList())
                            .forEach(titular -> RastroDeLectura.registrar(
                                    dsl,
                                    ctx.usuarioId(),
                                    titular,
                                    "HISTORIAL_PAGOS",
                                    "CU-10: bandeja de recargas (RECARGA_VER)",
                                    ipOrigen,
                                    ahora));
                    return leidas;
                })
                .stream()
                .map(BandejaDeRecargas::fila)
                .toList();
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
            var discrepancias = bandeja.discrepanciasDe(dsl, ordenId).stream()
                    .map(d -> new Discrepancia(d.tipo(), d.detectadaEn()))
                    .toList();
            var lineas = ficha.asientoId().stream()
                    .flatMap(id -> bandeja.lineasDelAsiento(dsl, id).stream())
                    .map(l -> {
                        var moneda = bo.aportaya.plataforma.dominio.Moneda.valueOf(l.moneda());
                        return new Linea(l.cuenta(), Dinero.de(l.debe(), moneda), Dinero.de(l.haber(), moneda));
                    })
                    .toList();
            return new Vista(fila(ficha.fila()), ficha.asientoId(), lineas, discrepancias);
        });
    }
}
