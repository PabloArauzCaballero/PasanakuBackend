package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisoDeCorreoCambiado;
import bo.aportaya.notificaciones.aplicacion.AvisoDeCorreoCambiado.Cambio;
import bo.aportaya.notificaciones.aplicacion.AvisoDeCorreoCambiado.Resultado;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CifradoDeContacto;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §6 · el aviso de que se cambio el correo: siempre en la app, y al correo de antes por la cola de envios. */
class CU80CorreoCambiadoTest extends BaseDeAvisoDeAcceso {

    private static final String LLAVE = "1:llave-de-contacto-solo-para-pruebas-01";

    @Test
    @DisplayName(
            "Dado un correo cambiado · Cuando se consume su aviso · Entonces queda en la app y en cola al anterior")
    void avisaEnLaAppYAlCorreoAnterior() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = fixtura.usuario();
            String nueva = "nueva-" + persona.toString().substring(0, 8) + "@ejemplo.test";
            String anterior = "anterior-" + persona.toString().substring(0, 8) + "@ejemplo.test";
            // El canal vigente ya es el nuevo: el de antes solo viaja en el aviso.
            fixtura.canalVerificado(persona, "CORREO", nueva);
            var sobre = new CifradoDeContacto(LLAVE, "1").cifrar(persona, anterior);
            var cambio = new Cambio(persona, Optional.of(sobre), UUID.randomUUID());
            UUID evento = UUID.randomUUID();

            assertThat(comoServicio(() -> aviso().registrar(evento, cambio))).isEqualTo(Resultado.DESPACHADO);
            assertThat(comoServicio(() -> aviso().registrar(evento, cambio))).isEqualTo(Resultado.DUPLICADO);

            assertThat(enBandeja(persona)).isEqualTo(1);
            assertThat(correosEnCola(persona)).containsExactly(anterior);
        });
    }

    @Test
    @DisplayName("Dado el primer correo de una cuenta · Cuando se consume su aviso · Entonces queda solo en la app")
    void sinCorreoAnteriorQuedaEnLaApp() {
        enTransaccionQueSeDeshace(() -> {
            // Como BANDEJA_INTERNA en la semilla real: sin proveedor activo de IN_APP el aviso no sale.
            fixtura.proveedor(
                    "BANDEJA_" + SufijoUnico.nuevo(), "IN_APP", 1, java.math.BigDecimal.ZERO, 100, true);
            UUID persona = fixtura.usuario();
            var cambio = new Cambio(persona, Optional.empty(), UUID.randomUUID());

            comoServicio(() -> aviso().registrar(UUID.randomUUID(), cambio));

            assertThat(enBandeja(persona)).isEqualTo(1);
            assertThat(correosEnCola(persona)).isEmpty();
        });
    }

    private static AvisoDeCorreoCambiado aviso() {
        return new AvisoDeCorreoCambiado(new Datos(dsl), new NotificacionRepositorio(), despachoCU, LLAVE, "1");
    }

    private static int enBandeja(UUID persona) {
        return (Integer) dsl.fetchValue(
                "SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona);
    }

    private static List<String> correosEnCola(UUID persona) {
        return dsl.fetch(
                        """
                        SELECT e.destinatario FROM notificaciones.envio_notificacion e
                        JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                        JOIN notificaciones.cola_envio c ON c.envio_id = e.id
                        WHERE n.usuario_id = ? AND e.canal = 'CORREO'
                        """,
                        persona)
                .getValues(0, String.class);
    }
}
