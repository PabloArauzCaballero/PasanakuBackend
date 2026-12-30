package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.Restitucion;
import bo.aportaya.nucleofinanciero.infraestructura.AvisosDeRestitucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-245 · no se cobra a quien debe sin avisarle: el cobro o el acuerdo se autorizan recien cuando vencio el plazo sin reclamo,
 * o cuando el reclamo se rechazo. Debe quien tiene la billetera que recibio la plata; si es de un negocio u organizacion, se
 * avisa a quienes la representan, que {@code publicidad} dice quienes son.
 *
 * <p>APAGADO por omision: se enciende cuando el aviso y su constancia esten comprobados en un entorno con Kafka.
 */
@Component
public class AvisoAlDeudor {

    private final boolean habilitado;
    private final AvisosDeRestitucionRepositorio avisos;
    private final ReversoRepositorio reversos;
    private final CuentaBilleteraRepositorio billeteras;
    private final Outbox outbox;
    private final int diasDeDescargo;

    public AvisoAlDeudor(
            @Value("${aportaya.restituciones.aviso-previo.habilitado}") boolean habilitado,
            AvisosDeRestitucionRepositorio avisos,
            ReversoRepositorio reversos,
            CuentaBilleteraRepositorio billeteras,
            Outbox outbox,
            @Value("${aportaya.restituciones.aviso-previo.dias-habiles}") int diasDeDescargo) {
        this.habilitado = habilitado;
        this.avisos = avisos;
        this.reversos = reversos;
        this.billeteras = billeteras;
        this.outbox = outbox;
        this.diasDeDescargo = diasDeDescargo;
    }

    private List<UUID> deudores(DSLContext dsl, UUID originalId) {
        return Datos.comoSistema(dsl, () -> reversos.original(dsl, originalId).orElseThrow().patas().stream()
                .filter(p -> "CREDITO".equals(p.sentido()))
                .map(p -> billeteras.ver(dsl, p.cuentaId()).orElseThrow().usuarioId())
                .filter(Objects::nonNull)
                .distinct()
                .toList());
    }

    private List<UUID> negocios(DSLContext dsl, UUID originalId) {
        return Datos.comoSistema(dsl, () -> reversos.original(dsl, originalId).orElseThrow().patas().stream()
                .filter(p -> "CREDITO".equals(p.sentido()))
                .flatMap(p -> avisos.negocioDe(dsl, p.cuentaId()).stream())
                .distinct()
                .toList());
    }

    /** Al pedir el cobro: se le manda el aviso a quien todavia no lo tiene pedido. */
    void avisar(DSLContext dsl, Restitucion r, ContextoSesion ctx, OffsetDateTime ahora) {
        if (!habilitado) {
            return;
        }
        for (UUID usuario : deudores(dsl, r.transaccionOriginalId())) {
            anotarYPedir(dsl, r.reversoId(), usuario, r.falta(), ctx.traza().id(), ahora);
        }
        for (UUID socio : negocios(dsl, r.transaccionOriginalId())) {
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.restitucion_de_negocio_por_avisar",
                            "reverso_transaccion",
                            r.reversoId(),
                            Map.of(
                                    "referenciaId", r.reversoId().toString(),
                                    "socioId", socio.toString(),
                                    "monto", r.falta().monto().toPlainString(),
                                    "moneda", r.falta().moneda().name()),
                            UUID.fromString(ctx.traza().id())));
        }
    }

    /**
     * {@code publicidad} contesto quienes representan al negocio: a cada uno su aviso. Solo si ese negocio recibio plata del
     * pago anulado; repetido, no vuelve a avisar.
     */
    int representantes(
            DSLContext dsl, Restitucion r, UUID socioId, List<UUID> personas, String traza, OffsetDateTime ahora) {
        if (!habilitado || !negocios(dsl, r.transaccionOriginalId()).contains(socioId)) {
            return 0;
        }
        return (int) personas.stream()
                .filter(usuario -> anotarYPedir(dsl, r.reversoId(), usuario, r.falta(), traza, ahora))
                .count();
    }

    private boolean anotarYPedir(
            DSLContext dsl, UUID reversoId, UUID usuario, Dinero falta, String traza, OffsetDateTime ahora) {
        // Las politicas de fila de esta tabla solo dejan pasar al sistema.
        if (!Datos.comoSistema(dsl, () -> avisos.anotar(dsl, reversoId, usuario, ahora))) {
            return false;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.restitucion_por_avisar",
                        "reverso_transaccion",
                        reversoId,
                        Map.of(
                                "referenciaId", reversoId.toString(),
                                "usuarioId", usuario.toString(),
                                "monto", falta.monto().toPlainString(),
                                "moneda", falta.moneda().name(),
                                "diasHabilesDeDescargo", Integer.toString(diasDeDescargo)),
                        UUID.fromString(traza)));
        return true;
    }

    /** Al autorizar el cobro. */
    void exigirAvisado(DSLContext dsl, Restitucion r, OffsetDateTime ahora) {
        if (!habilitado) {
            return;
        }
        var deudores = deudores(dsl, r.transaccionOriginalId());
        var conNegocio = !negocios(dsl, r.transaccionOriginalId()).isEmpty();
        if (deudores.isEmpty() && !conNegocio) {
            throw noSeCobra("No hay una persona a quien avisarle: no se puede cobrar desde aca.");
        }
        var filas = Datos.comoSistema(dsl, () -> avisos.delReverso(dsl, r.reversoId()));
        var avisados = new LinkedHashSet<>(deudores);
        filas.forEach(a -> avisados.add(a.usuarioId()));
        if (conNegocio && avisados.size() == deudores.size()) {
            throw noSeCobra("Al negocio que debe todavia no le salio el aviso a nadie que lo represente.");
        }
        for (UUID usuario : avisados) {
            var aviso = filas.stream()
                    .filter(a -> a.usuarioId().equals(usuario))
                    .findFirst()
                    .filter(a -> a.fechaLimite().isPresent())
                    .orElseThrow(() -> noSeCobra("A quien debe todavia no le quedo guardado el aviso."));
            var reclamo = aviso.estadoDelReclamo().orElse("");
            if (reclamo.equals("ABIERTO")) {
                throw noSeCobra("Hay un reclamo sin resolver.");
            }
            if (reclamo.equals("ACEPTADO")) {
                throw noSeCobra("El reclamo se acepto: esa plata no se cobra.");
            }
            if (reclamo.isEmpty() && !aviso.fechaLimite().get().isBefore(ahora)) {
                throw noSeCobra("Todavia corre el plazo para reclamar.");
            }
        }
    }

    private static ErrorDeNegocio noSeCobra(String porQue) {
        return new ErrorDeNegocio(CodigoError.de(245, 10), porQue);
    }
}
