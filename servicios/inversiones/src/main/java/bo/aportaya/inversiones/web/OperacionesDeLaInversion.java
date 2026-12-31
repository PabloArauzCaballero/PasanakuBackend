package bo.aportaya.inversiones.web;

import bo.aportaya.inversiones.aplicacion.CorridasDeDosPersonas;
import bo.aportaya.inversiones.aplicacion.OperacionesProgramables;
import bo.aportaya.inversiones.aplicacion.VistaCorrida;
import bo.aportaya.inversiones.web.generado.modelo.Corrida;
import bo.aportaya.inversiones.web.generado.modelo.CorridaPorAprobar;
import bo.aportaya.inversiones.web.generado.modelo.ListaDeCorridas;
import bo.aportaya.inversiones.web.generado.modelo.PaginaDeCorridasPorAprobar;
import bo.aportaya.inversiones.web.generado.modelo.SalidaSincronizacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.CursorDePagina;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Las operaciones de plataforma de {@code /inversiones} (sincronizar, devengar, reintentar,
 * ver las corridas). La clave de idempotencia que el contrato exige llega hasta
 * {@link OperacionesProgramables}, que la reserva: aca solo se traduce la forma.
 */
@Component
class OperacionesDeLaInversion {

    private final OperacionesProgramables operaciones;
    private final CorridasDeDosPersonas aMano;

    OperacionesDeLaInversion(OperacionesProgramables operaciones, CorridasDeDosPersonas aMano) {
        this.operaciones = operaciones;
        this.aMano = aMano;
    }

    SalidaSincronizacion catalogo(UUID clave, ContextoSesion ctx) {
        return sincronizacion(operaciones.sincronizarCatalogo(clave.toString(), OperacionesProgramables.API, ctx));
    }

    SalidaSincronizacion valores(UUID clave, ContextoSesion ctx) {
        return sincronizacion(operaciones.sincronizarValores(clave.toString(), OperacionesProgramables.API, ctx));
    }

    Corrida devengo(UUID clave, LocalDate fecha, String motivo, ContextoSesion ctx) {
        return corrida(aMano.pedirDevengo(fecha, motivo, clave.toString(), ctx));
    }

    Corrida reintento(UUID clave, Integer limite, String motivo, ContextoSesion ctx) {
        int tope = limite == null ? 0 : limite; // cero = el de una vuelta del reloj
        return corrida(aMano.pedirReintento(tope, motivo, clave.toString(), ctx));
    }

    Corrida aprobar(UUID corridaId, ContextoSesion ctx) {
        return corrida(aMano.aprobar(corridaId, ctx));
    }

    Corrida rechazar(UUID corridaId, String motivo, ContextoSesion ctx) {
        return corrida(aMano.rechazar(corridaId, motivo, ctx));
    }

    PaginaDeCorridasPorAprobar pendientes(CursorDePagina cursor, int limite, ContextoSesion ctx) {
        var filas = aMano.pendientes(cursor.fecha(), cursor.id(), limite + 1, ctx);
        var pagina = new PaginaDeCorridasPorAprobar();
        filas.stream().limit(limite).forEach(p -> pagina.addItemsItem(porAprobar(p, ctx.usuarioId())));
        if (filas.size() > limite) {
            var ultima = filas.get(limite - 1).corrida();
            pagina.setProximoDespuesDe(ultima.iniciadaEn().withOffsetSameInstant(ZoneOffset.UTC));
            pagina.setProximoDespuesDeId(ultima.id());
        }
        return pagina;
    }

    private static CorridaPorAprobar porAprobar(CorridasDeDosPersonas.Pendiente p, UUID quien) {
        var c = p.corrida();
        var s = new CorridaPorAprobar();
        s.setCorridaId(c.id());
        s.setOperacion(CorridaPorAprobar.OperacionEnum.fromValue(c.operacion()));
        if (OperacionesProgramables.DEVENGAR.equals(c.operacion())) {
            s.setFecha(LocalDate.parse(c.parametro()));
        }
        s.setAlcance(p.alcance());
        s.setSolicitadaPor(c.pedidaPor());
        s.setSolicitadaEn(c.iniciadaEn().withOffsetSameInstant(ZoneOffset.UTC));
        s.setMotivo(p.motivo() == null ? "Sin motivo: se pidió antes de que fuera obligatorio." : p.motivo());
        if (quien.equals(c.pedidaPor())) {
            s.setImpedimento(CorridaPorAprobar.ImpedimentoEnum.LA_PEDISTE);
        }
        return s;
    }

    ListaDeCorridas corridas(String operacion, Integer limite, ContextoSesion ctx) {
        var lista = new ListaDeCorridas();
        operaciones
                .corridas(operacion, limite == null ? 50 : limite, ctx)
                .forEach(c -> lista.addCorridasItem(corrida(c)));
        return lista;
    }

    private static Corrida corrida(VistaCorrida c) {
        var s = new Corrida();
        s.setCorridaId(c.id());
        s.setOperacion(Corrida.OperacionEnum.fromValue(c.operacion()));
        s.setClave(c.clave());
        s.setOrigen(Corrida.OrigenEnum.fromValue(c.origen()));
        s.setEstado(Corrida.EstadoEnum.fromValue(c.estado()));
        s.setResultado(c.resultado());
        s.setError(c.error());
        s.setIniciadaEn(c.iniciadaEn());
        s.setTerminadaEn(c.terminadaEn() == null ? null : c.terminadaEn().withOffsetSameInstant(ZoneOffset.UTC));
        s.setParametro(c.parametro());
        s.setPedidaPor(c.pedidaPor());
        return s;
    }

    private static SalidaSincronizacion sincronizacion(Map<String, String> r) {
        var s = new SalidaSincronizacion();
        s.setNuevos(Integer.parseInt(r.get("nuevos")));
        s.setProductos(Integer.parseInt(r.get("productos")));
        return s;
    }
}
