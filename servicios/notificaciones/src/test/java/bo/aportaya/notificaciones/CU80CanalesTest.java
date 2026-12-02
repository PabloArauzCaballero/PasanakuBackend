package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.SalidaDespacho;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R12-05 y R12-08 (REV-12) · los canales de un mismo hecho, al confirmarse: aislados entre si (un canal sin plantilla no
 * tumba a los demas) y respetando el catalogo (un solo canal externo, el primero viable de {@code cadena_respaldo}).
 * PostgreSQL real.
 */
class CU80CanalesTest extends BaseDeNotificaciones {

    private static final String CUERPO = "Hola {{nombre}}.";

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Un evento obligatorio con su politica de canales, como lo siembra el catalogo. */
    private UUID evento(String cadena) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.evento_notificable
                    (id, tipo, descripcion, categoria, es_obligatorio, prioridad, es_transaccional,
                     permite_agrupacion, ventana_deduplicacion_min, canales_permitidos, cadena_respaldo, activo)
                VALUES (?, ?, 'Evento de prueba', 'TRANSACCIONAL', true, 'ALTA', true, false, 5,
                        'IN_APP,PUSH,CORREO', ?, true)
                """,
                id,
                "canales." + id.toString().substring(0, 8),
                cadena);
        return id;
    }

    private List<SalidaDespacho> prepararYConfirmar(UUID evento, UUID usuario, List<String> canales) {
        ContextoSesion ctx = contextoDe(usuario);
        return transaccion.execute(e -> {
            for (String canal : canales) {
                despachoCU.prepararEn(
                        dsl,
                        new EntradaDespacho(
                                evento,
                                usuario,
                                canal,
                                "PL-" + canal,
                                Map.of("nombre", "Ana"),
                                false,
                                "H:" + evento + ":" + canal),
                        ctx);
            }
            return despachoCU.confirmarEn(dsl, "H:" + evento + ":", ctx);
        });
    }

    private int envios(String canal) {
        return contar("SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE canal = ?", canal);
    }

    @Test
    @DisplayName(
            "rechaza un canal sin plantilla: Dado un hecho por IN_APP y CORREO, sin plantilla aprobada para CORREO · Cuando se confirma · Entonces IN_APP sale y CORREO queda SUPRIMIDA con su motivo, sin revertir nada")
    void unCanalSinPlantillaNoTumbaALosDemas() {
        UUID usuario = fixtura.usuario();
        UUID evento = evento("CORREO");
        fixtura.plantilla("PL-IN_APP", evento, "IN_APP", CUERPO);
        fixtura.canalVerificado(usuario, "CORREO", "sintetico@ejemplo.invalid");
        fixtura.proveedor("BANDEJA_CANALES", "IN_APP", 1, BigDecimal.ZERO, 100, true);
        fixtura.proveedor("CORREO_CANALES", "CORREO", 3, new BigDecimal("0.0200"), 100, true);

        var salidas = prepararYConfirmar(evento, usuario, List.of("IN_APP", "CORREO"));

        assertThat(salidas).extracting(SalidaDespacho::estado).containsExactly("ENCOLADA", "SUPRIMIDA");
        assertThat(salidas.get(1).motivoNoEnvio()).contains("No hay plantilla aprobada");
        assertThat(envios("IN_APP")).isEqualTo(1);
        assertThat(envios("CORREO")).isZero();
    }

    @Test
    @DisplayName(
            "rechaza el respaldo innecesario: Dado PUSH y CORREO viables y la cadena PUSH>CORREO · Cuando se confirma · Entonces sale la bandeja y SOLO PUSH; CORREO queda como respaldo no usado")
    void respetaLaCadenaDeRespaldo() {
        UUID usuario = fixtura.usuario();
        UUID evento = evento("PUSH>CORREO");
        for (String canal : List.of("IN_APP", "PUSH", "CORREO")) {
            fixtura.plantilla("PL-" + canal, evento, canal, CUERPO);
        }
        fixtura.canalVerificado(usuario, "PUSH", "token-push-sintetico");
        fixtura.canalVerificado(usuario, "CORREO", "sintetico@ejemplo.invalid");
        fixtura.proveedor("BANDEJA_CANALES", "IN_APP", 1, BigDecimal.ZERO, 100, true);
        fixtura.proveedor("PUSH_CANALES", "PUSH", 2, BigDecimal.ZERO, 100, true);
        fixtura.proveedor("CORREO_CANALES", "CORREO", 3, new BigDecimal("0.0200"), 100, true);

        // Preparados en el orden «equivocado» a proposito: manda la cadena, no el orden de llegada.
        var salidas = prepararYConfirmar(evento, usuario, List.of("CORREO", "PUSH", "IN_APP"));

        assertThat(envios("IN_APP")).isEqualTo(1);
        assertThat(envios("PUSH")).isEqualTo(1);
        assertThat(envios("CORREO")).isZero();
        assertThat(salidas).anySatisfy(s -> assertThat(s.motivoNoEnvio())
                .contains("Respaldo no necesario: el aviso ya salio por PUSH"));
    }
}
