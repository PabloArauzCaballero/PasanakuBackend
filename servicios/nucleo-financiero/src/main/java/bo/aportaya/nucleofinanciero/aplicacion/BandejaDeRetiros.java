package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRetirosRepositorio.Cursor;
import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRetirosRepositorio.Filtro;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-11 · la bandeja de retiros de operacion. Un retiro sale solo hacia el proveedor; aca se ve el que no salio. El permiso
 * ({@code RETIRO_VER}) lo exige la pagina. Nada se aprueba ni se cancela desde aca (F2.L4.M01).
 */
@Service
public class BandejaDeRetiros {

    /** Los que todavia tienen la plata de la persona apartada. */
    static final List<String> EN_CURSO = List.of("PENDIENTE", "AUTORIZADA", "EN_PROCESO");

    private static final List<String> TODOS =
            List.of("PENDIENTE", "AUTORIZADA", "EN_PROCESO", "PAGADA", "RECHAZADA", "REVERSADA");

    private final Datos datos;
    private final BandejaDeRetirosRepositorio bandeja;
    private final CuentaBilleteraRepositorio cuentas;
    private final Reloj reloj;
    private final Duration trabadoDespuesDe;

    public BandejaDeRetiros(
            Datos datos,
            BandejaDeRetirosRepositorio bandeja,
            CuentaBilleteraRepositorio cuentas,
            Reloj reloj,
            @Value("${aportaya.retiro.trabado-despues-de}") Duration trabadoDespuesDe) {
        if (trabadoDespuesDe.isNegative() || trabadoDespuesDe.isZero()) {
            throw new IllegalArgumentException("aportaya.retiro.trabado-despues-de debe ser mayor que cero");
        }
        this.datos = datos;
        this.bandeja = bandeja;
        this.cuentas = cuentas;
        this.reloj = reloj;
        this.trabadoDespuesDe = trabadoDespuesDe;
    }

    /** {@code estado} vacio = los que estan en curso. {@code TODOS} = la historia completa, del mas nuevo al mas viejo. */
    public record Pedido(
            Optional<String> estado,
            Optional<OffsetDateTime> pedidoAntesDe,
            Optional<OffsetDateTime> despuesDeFecha,
            Optional<UUID> despuesDeId,
            int limite) {}

    /** Sin datos de la persona ni de su cuenta de destino. {@code trabado}: en curso hace mas de lo normal. */
    public record Fila(
            UUID id,
            UUID cuentaId,
            String estado,
            Dinero solicitado,
            Dinero costo,
            Dinero neto,
            Optional<String> alerta,
            OffsetDateTime solicitadaEn,
            Optional<OffsetDateTime> pagadaEn,
            boolean trabado) {}

    /** {@code trabados}: cuantos hay en total, no en la pagina. */
    public record Pagina(
            List<Fila> items, int trabados, Optional<OffsetDateTime> proximoFecha, Optional<UUID> proximoId) {}

    /** Deja una fila de rastro por titular listado, en la misma transaccion (regla 90.2.7): si no se puede, no se muestra. */
    @Transactional
    public Pagina listar(Pedido pedido, ContextoSesion ctx, String ipOrigen) {
        if (pedido.despuesDeFecha().isPresent() != pedido.despuesDeId().isPresent()) {
            throw invalido("El cursor de la bandeja va completo: despuesDeFecha y despuesDeId juntos.");
        }
        List<String> estados = pedido.estado().map(BandejaDeRetiros::estados).orElse(EN_CURSO);
        var filtro = new Filtro(estados, pedido.pedidoAntesDe(), EN_CURSO.containsAll(estados));
        var cursor = pedido.despuesDeFecha()
                .map(f -> new Cursor(f, pedido.despuesDeId().orElseThrow()));
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        OffsetDateTime limiteNormal = ahora.minus(trabadoDespuesDe);
        return datos.conContexto(ctx, dsl -> {
            var leidas = bandeja.listar(dsl, filtro, cursor, pedido.limite());
            cuentas.titularesDe(dsl, leidas.stream().map(f -> f.cuentaId()).toList())
                    .forEach(titular -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            titular,
                            "HISTORIAL_PAGOS",
                            "CU-11: bandeja de retiros (RETIRO_VER)",
                            ipOrigen,
                            ahora));
            var items = leidas.stream().map(f -> fila(f, limiteNormal)).toList();
            // Pagina llena: puede haber mas y el cursor es la ultima fila. Pagina corta: se termino.
            Optional<Fila> ultima =
                    items.size() == pedido.limite() ? Optional.of(items.get(items.size() - 1)) : Optional.empty();
            return new Pagina(
                    items,
                    bandeja.enCursoDesdeAntesDe(dsl, EN_CURSO, limiteNormal),
                    ultima.map(Fila::solicitadaEn),
                    ultima.map(Fila::id));
        });
    }

    private static List<String> estados(String pedido) {
        if ("TODOS".equals(pedido)) {
            return TODOS;
        }
        if (!TODOS.contains(pedido)) {
            throw invalido("Ese estado de retiro no existe.");
        }
        return List.of(pedido);
    }

    private static Fila fila(BandejaDeRetirosRepositorio.Fila f, OffsetDateTime limiteNormal) {
        return new Fila(
                f.id(),
                f.cuentaId(),
                f.estado(),
                f.solicitado(),
                f.costo(),
                f.neto(),
                f.alerta(),
                f.solicitadaEn(),
                f.pagadaEn(),
                EN_CURSO.contains(f.estado()) && !f.solicitadaEn().isAfter(limiteNormal));
    }

    private static ErrorDeNegocio invalido(String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(11, 21), mensaje);
    }
}
