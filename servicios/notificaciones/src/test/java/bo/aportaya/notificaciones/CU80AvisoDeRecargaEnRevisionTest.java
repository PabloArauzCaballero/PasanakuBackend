package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada;
import bo.aportaya.notificaciones.infraestructura.push.HechoDelEnvio;
import bo.aportaya.plataforma.datos.Datos;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El aviso de una recarga cobrada sin acreditar abre esa recarga, desde la bandeja y desde el push. */
class CU80AvisoDeRecargaEnRevisionTest extends BaseDeMovimientos {

    @Test
    @DisplayName(
            "Dada una recarga cobrada sin acreditar · Cuando sale su aviso · Entonces la bandeja y el push abren esa recarga")
    void abreEsaRecarga() {
        proveedorDePush();
        UUID persona = personaConTelefono();
        UUID orden = UUID.randomUUID();

        llega(
                "aportaya.nucleo_financiero.recarga_sin_acreditar",
                UUID.randomUUID(),
                UUID.randomUUID(),
                DE_NOCHE,
                "{\"ordenId\":\"%s\",\"usuarioId\":\"%s\",\"cuentaBilleteraId\":\"%s\",\"monto\":\"150.00\",\"moneda\":\"BOB\"}"
                        .formatted(orden, persona, UUID.randomUUID()));

        String destino = "/billetera/recargas/" + orden;
        assertThat(dslFixtura.fetchValue(
                        "SELECT url_accion FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona))
                .isEqualTo(destino);

        UUID envio = (UUID) dslFixtura.fetchValue(
                """
                SELECT e.id FROM notificaciones.envio_notificacion e
                  JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                 WHERE n.usuario_id = ? AND e.canal = 'PUSH'""",
                persona);
        var texto = AvisoEnPantallaBloqueada.de("RECARGA_SIN_ACREDITAR").orElseThrow();
        var hechos = new HechoDelEnvio(
                new Datos(dsl), java.util.Objects.requireNonNull(transaccion.getTransactionManager()));
        assertThat(hechos.ruta(envio, texto)).isEqualTo(destino);
        assertThat(hechos.ruta(UUID.randomUUID(), texto)).isEqualTo("/billetera/extracto");
    }
}
