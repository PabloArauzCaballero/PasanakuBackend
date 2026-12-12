package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria;
import bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.EstadoDeCanales.DeCanal;
import bo.aportaya.notificaciones.dominio.EstadoDeCanales.Estado;
import bo.aportaya.notificaciones.infraestructura.PlataformaDeMensajeriaRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L11 · Sistemas › Proveedores (registration) and the per-channel state of Mensajeria, against real Postgres.
 * Synthetic data: codes, URLs and secret NAMES are invented for the test and point nowhere.
 */
class CU83AltaYEstadoDeProveedoresTest extends BaseDeNotificaciones {

    private final DarDeAltaProveedorDeMensajeria alta =
            new DarDeAltaProveedorDeMensajeria(new Datos(dsl), new PlataformaDeMensajeriaRepositorio());
    private final ContextoSesion operador =
            ContextoSesion.de(UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static String codigo() {
        return "PRV_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private DarDeAltaProveedorDeMensajeria.Alta datos(String codigo, List<String> canales) {
        return new DarDeAltaProveedorDeMensajeria.Alta(
                codigo, " Proveedor sintetico ", canales, "https://proveedor.invalid/api", "SECRETO_DE_PRUEBA", 10, 50);
    }

    private ConsultarEstadoDeLaMensajeria estado(boolean despacho, String correo) {
        return new ConsultarEstadoDeLaMensajeria(
                new Datos(dsl), new ProveedorRepositorio(correo), despacho, correo, false, "simulado");
    }

    private static DeCanal de(ConsultarEstadoDeLaMensajeria.Estado e, Canal canal) {
        return e.canales().stream().filter(c -> c.canal() == canal).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("El alta crea la fila INACTIVA, con salud 100, canales ordenados y sin pedir costo")
    void alta() {
        String codigo = codigo();

        var creado = transaccion.execute(t -> alta.darDeAlta(datos(codigo, List.of("SMS", "CORREO")), operador));

        assertThat(creado.activo()).isFalse();
        assertThat(creado.nombre()).isEqualTo("Proveedor sintetico");
        assertThat(creado.canales()).isEqualTo("CORREO,SMS");
        assertThat(creado.salud().toPlainString()).isEqualTo("100.00");
        assertThat(dslFixtura.fetchValue(
                        "SELECT referencia_credenciales FROM notificaciones.proveedor_mensajeria WHERE codigo = ?", codigo))
                .isEqualTo("SECRETO_DE_PRUEBA");
    }

    @Test
    @DisplayName("Un codigo repetido es AP-CU83-07 y no pisa la fila; un canal que no lleva proveedor es AP-CU83-08")
    void rechazos() {
        String codigo = codigo();
        transaccion.execute(t -> alta.darDeAlta(datos(codigo, List.of("SMS")), operador));

        assertThatThrownBy(() -> transaccion.execute(t -> alta.darDeAlta(datos(codigo, List.of("PUSH")), operador)))
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU83-07");
        assertThat(dslFixtura.fetchValue(
                        "SELECT canales_soportados FROM notificaciones.proveedor_mensajeria WHERE codigo = ?", codigo))
                .isEqualTo("SMS");
        assertThatThrownBy(() -> transaccion.execute(t -> alta.darDeAlta(datos(codigo(), List.of("IN_APP")), operador)))
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU83-08");
    }

    @Test
    @DisplayName("Estado: despacho apagado, canal sin filas SIN_CONFIGURAR, correo simulado SIMULADO")
    void estadoSimulado() {
        transaccion.execute(t -> alta.darDeAlta(datos(codigo(), List.of("CORREO")), operador));

        var e = transaccion.execute(t -> estado(false, "simulado").consultar(operador));

        assertThat(e.despachoHabilitado()).isFalse();
        assertThat(de(e, Canal.CORREO).estado()).isEqualTo(Estado.SIMULADO);
        assertThat(de(e, Canal.WHATSAPP).estado()).isEqualTo(Estado.SIN_CONFIGURAR);
    }

    @Test
    @DisplayName("Estado con el correo real: la fila recien dada de alta (inactiva) deja el canal INACTIVO")
    void estadoInactivo() {
        transaccion.execute(t -> alta.darDeAlta(datos(codigo(), List.of("CORREO")), operador));

        var e = transaccion.execute(t -> estado(true, "gmail_api").consultar(operador));

        assertThat(e.despachoHabilitado()).isTrue();
        assertThat(de(e, Canal.CORREO)).isEqualTo(new DeCanal(Canal.CORREO, Estado.INACTIVO, 0, 1));
    }
}
