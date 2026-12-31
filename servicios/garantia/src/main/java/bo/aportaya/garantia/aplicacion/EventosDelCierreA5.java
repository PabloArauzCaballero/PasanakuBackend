package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AsientoDeDevolucionDelFondo;
import bo.aportaya.garantia.dominio.AsientosDelCierreA5;
import bo.aportaya.garantia.dominio.CierreDelCiclo;
import bo.aportaya.garantia.dominio.RepartoDelCierreA5;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/** Lo que el cierre del modelo A publica, en la MISMA transaccion que lo escribe (outbox). */
final class EventosDelCierreA5 {

    private EventosDelCierreA5() {}

    static void emitir(
            DSLContext dsl,
            Outbox outbox,
            UUID grupoId,
            FondoRepositorio.Fondo fondo,
            RepartoDelCierreA5.Cierre cierre,
            List<Map<String, Object>> devoluciones,
            UUID correlationId) {
        UUID fondoId = fondo.id();
        Dinero devuelto = cierre.totalDevuelto();
        Dinero castigado = cierre.compensado().mas(cierre.repartido());
        if (!devuelto.esCero()) {
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "garantia.fondo_devuelto",
                            "fondo_garantia",
                            fondoId,
                            Map.of(
                                    "grupoId", grupoId.toString(),
                                    "totalAportado", cierre.totalAportado().toString(),
                                    "totalDevuelto", devuelto.toString(),
                                    "consumidoPorCoberturas",
                                            cierre.totalAportado()
                                                    .menos(devuelto)
                                                    .toString(),
                                    "beneficiarios", Integer.toString(devoluciones.size()),
                                    "asiento", new AsientoDeDevolucionDelFondo(fondoId, devuelto).comoCarga(),
                                    "devoluciones", List.copyOf(devoluciones)),
                            correlationId));
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "garantia.fondo_cerrado",
                        "fondo_garantia",
                        fondoId,
                        Map.of(
                                "grupoId", grupoId.toString(),
                                "totalAportado", cierre.totalAportado().toString(),
                                "totalDevuelto", devuelto.toString(),
                                "incobrable", castigado.toString(),
                                "moneda", fondo.moneda().name(),
                                "asiento", AsientosDelCierreA5.castigo(fondoId, cierre),
                                "asientos",
                                        Map.of(
                                                "castigo", CierreDelCiclo.asientoDelCastigo(castigado),
                                                "devolucion", CierreDelCiclo.asientoDeLaDevolucion(devuelto))),
                        correlationId));
    }
}
