package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.dominio.HorarioDeAtencion;
import bo.aportaya.publicidad.dominio.HorarioDeAtencion.Tramo;
import bo.aportaya.publicidad.dominio.Sucursal;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEdicionDeSucursal;
import bo.aportaya.publicidad.web.generado.modelo.EntradaSucursal;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeSucursales;
import bo.aportaya.publicidad.web.generado.modelo.TramoHorario;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** CU-161 · la sucursal al contrato y de vuelta. Las coordenadas viajan como cadena con seis decimales. */
public final class MapeoDeSucursales {

    private static final int DECIMALES = 6;

    private MapeoDeSucursales() {}

    public static bo.aportaya.publicidad.web.generado.modelo.Sucursal sucursal(Sucursal s) {
        return new bo.aportaya.publicidad.web.generado.modelo.Sucursal(
                        s.id(),
                        s.nombre(),
                        s.direccion(),
                        s.ciudad(),
                        s.latitud().setScale(DECIMALES, RoundingMode.HALF_UP).toPlainString(),
                        s.longitud().setScale(DECIMALES, RoundingMode.HALF_UP).toPlainString(),
                        s.horario().tramos().stream()
                                .map(t -> new TramoHorario(t.dia(), t.abre(), t.cierra()))
                                .toList(),
                        s.activa()
                                ? bo.aportaya.publicidad.web.generado.modelo.Sucursal.EstadoEnum.ACTIVA
                                : bo.aportaya.publicidad.web.generado.modelo.Sucursal.EstadoEnum.INACTIVA)
                .referencia(s.referencia());
    }

    public static ListaDeSucursales lista(List<Sucursal> sucursales) {
        return new ListaDeSucursales(
                sucursales.stream().map(MapeoDeSucursales::sucursal).toList());
    }

    static Sucursal.Datos datos(EntradaSucursal e) {
        return new Sucursal.Datos(
                e.getNombre().strip(),
                e.getDireccion().strip(),
                e.getCiudad().strip(),
                opcional(e.getReferencia()),
                new BigDecimal(e.getLatitud()),
                new BigDecimal(e.getLongitud()),
                horario(e.getHorario()));
    }

    static Sucursal.Datos datos(EntradaEdicionDeSucursal e) {
        return new Sucursal.Datos(
                e.getNombre().strip(),
                e.getDireccion().strip(),
                e.getCiudad().strip(),
                opcional(e.getReferencia()),
                new BigDecimal(e.getLatitud()),
                new BigDecimal(e.getLongitud()),
                horario(e.getHorario()));
    }

    private static HorarioDeAtencion horario(List<TramoHorario> tramos) {
        return new HorarioDeAtencion(tramos.stream()
                .map(t -> new Tramo(t.getDia(), t.getAbre(), t.getCierra()))
                .toList());
    }

    private static String opcional(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }
}
