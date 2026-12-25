package bo.aportaya.publicidad;

import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Consulta;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Arma la consulta de CU-140 de a un filtro, para que cada caso diga solo lo que cambia. */
final class Pedido {
    private String latitud, longitud, q, categoria;
    private Integer radioKm;
    private UUID socio;
    private String precioMin, precioMax;
    private String orden = "RECIENTES";
    private String cursor;
    private OffsetDateTime fecha;
    private UUID id;
    private Integer entrega, calificacion;
    private int limite = 20;

    Pedido q(String valor) {
        q = valor;
        return this;
    }

    Pedido categoria(String valor) {
        categoria = valor;
        return this;
    }

    Pedido socio(UUID valor) {
        socio = valor;
        return this;
    }

    Pedido precios(String min, String max) {
        precioMin = min;
        precioMax = max;
        return this;
    }

    Pedido orden(String valor) {
        orden = valor;
        return this;
    }

    Pedido cursor(String valor) {
        cursor = valor;
        return this;
    }

    Pedido despues(OffsetDateTime f, UUID i) {
        fecha = f;
        id = i;
        return this;
    }

    Pedido entrega(Integer valor) {
        entrega = valor;
        return this;
    }

    Pedido calificacion(Integer valor) {
        calificacion = valor;
        return this;
    }

    Pedido desde(String lat, String lon, Integer km) {
        latitud = lat;
        longitud = lon;
        radioKm = km;
        return this;
    }

    Pedido limite(int valor) {
        limite = valor;
        return this;
    }

    Consulta armar() {
        return new Consulta(
                Optional.ofNullable(q),
                Optional.ofNullable(categoria),
                Optional.ofNullable(socio),
                Optional.ofNullable(precioMin),
                Optional.ofNullable(precioMax),
                Optional.ofNullable(entrega),
                Optional.ofNullable(calificacion),
                Optional.ofNullable(orden),
                Optional.ofNullable(cursor),
                Optional.ofNullable(fecha),
                Optional.ofNullable(id),
                Optional.ofNullable(latitud),
                Optional.ofNullable(longitud),
                Optional.ofNullable(radioKm),
                limite);
    }
}
