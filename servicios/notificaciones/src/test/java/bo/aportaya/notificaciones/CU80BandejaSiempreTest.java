package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.SalidaDespacho;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D-15 (Pablo, 2026-12-03, «Sí, siempre en bandeja») · todo aviso que sale, por correo, push o ambos, deja su fila en la
 * bandeja de la app, y UNA sola por hecho: ni el hecho multicanal, ni el respaldo, ni el reintento la duplican.
 * PostgreSQL real; datos sinteticos ({@code @ejemplo.invalid}).
 */
class CU80BandejaSiempreTest extends BaseDeNotificaciones {

    private static final String CUERPO = "Hola {{nombre}}.";

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
        adaptador.reiniciar();
    }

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
                "bandeja." + id.toString().substring(0, 8),
                cadena);
        return id;
    }

    private void canalesViables(UUID usuario, UUID evento, List<String> conPlantilla) {
        for (String canal : conPlantilla) {
            fixtura.plantilla("PL-" + canal, evento, canal, CUERPO);
        }
        fixtura.canalVerificado(usuario, "PUSH", "token-push-sintetico");
        fixtura.canalVerificado(usuario, "CORREO", "sintetico@ejemplo.invalid");
        fixtura.proveedor("BANDEJA_D15", "IN_APP", 1, BigDecimal.ZERO, 100, true);
        fixtura.proveedor("PUSH_D15", "PUSH", 2, BigDecimal.ZERO, 100, true);
        fixtura.proveedor("CORREO_D15", "CORREO", 3, new BigDecimal("0.0200"), 100, true);
    }

    private void prepararYConfirmar(UUID evento, UUID usuario, List<String> canales) {
        ContextoSesion ctx = contextoDe(usuario);
        transaccion.execute(e -> {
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

    /** Como lo hacen AvisosConsultados y RecordatoriosDeAportes: cada canal del hecho, en UNA transaccion. */
    private List<SalidaDespacho> despacharHecho(UUID evento, UUID usuario, String hecho, List<String> canales) {
        ContextoSesion ctx = contextoDe(usuario);
        return transaccion.execute(e -> canales.stream()
                .map(canal -> despachoCU.despacharEn(
                        dsl,
                        new EntradaDespacho(
                                evento, usuario, canal, "PL-" + canal, Map.of("nombre", "Ana"), false, hecho + canal),
                        ctx))
                .toList());
    }

    private int filasDeBandeja(UUID usuario) {
        return contar("SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", usuario);
    }

    private String canalDeLaFila(UUID usuario) {
        return String.valueOf(dslFixtura.fetchValue(
                """
                SELECT n.contexto->>'canal' FROM notificaciones.bandeja_entrada b
                  JOIN notificaciones.notificacion n ON n.id = b.notificacion_id
                 WHERE b.usuario_id = ?
                """,
                usuario));
    }

    @Test
    @DisplayName(
            "Dado un hecho por IN_APP y PUSH (cadena PUSH>CORREO) · Cuando se confirma · Entonces salen la bandeja y el PUSH, y el usuario tiene UNA fila en su bandeja")
    void unHechoMulticanalDejaUnaSolaFila() {
        UUID usuario = fixtura.usuario();
        UUID evento = evento("PUSH>CORREO");
        canalesViables(usuario, evento, List.of("IN_APP", "PUSH", "CORREO"));

        prepararYConfirmar(evento, usuario, List.of("CORREO", "PUSH", "IN_APP"));

        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE canal IN ('IN_APP','PUSH')"))
                .isEqualTo(2);
        assertThat(filasDeBandeja(usuario)).isEqualTo(1);
        assertThat(canalDeLaFila(usuario)).isEqualTo("IN_APP");
    }

    @Test
    @DisplayName(
            "limite · Dado un hecho cuyo IN_APP no tiene plantilla aprobada · Cuando sale solo por CORREO · Entonces el correo igual deja su fila en la bandeja, con el texto aprobado")
    void unHechoQueSaleSoloPorCorreoDejaFila() {
        UUID usuario = fixtura.usuario();
        UUID evento = evento("CORREO");
        canalesViables(usuario, evento, List.of("CORREO"));

        prepararYConfirmar(evento, usuario, List.of("IN_APP", "CORREO"));

        assertThat(filasDeBandeja(usuario)).isEqualTo(1);
        assertThat(canalDeLaFila(usuario)).isEqualTo("CORREO");
        assertThat(String.valueOf(dslFixtura.fetchValue(
                        "SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", usuario)))
                .isEqualTo("Hola Ana.");
    }

    @Test
    @DisplayName(
            "limite · Dado un hecho SIN IN_APP cuyo PUSH va a la cola muerta · Cuando sale el CORREO de respaldo · Entonces sigue habiendo UNA fila en la bandeja (la del PUSH)")
    void elRespaldoNoDuplicaLaFila() {
        UUID usuario = fixtura.usuario();
        UUID evento = evento("PUSH>CORREO");
        canalesViables(usuario, evento, List.of("PUSH", "CORREO"));
        prepararYConfirmar(evento, usuario, List.of("PUSH", "CORREO"));
        assertThat(filasDeBandeja(usuario)).isEqualTo(1);
        dslFixtura.execute("UPDATE notificaciones.envio_notificacion SET max_intentos = 1 WHERE canal = 'PUSH'");
        adaptador.proveedoresQueFallan = Set.of("PUSH_D15");

        loteCU.ejecutar(new EntradaLote("TRANSACCIONAL", 10), contextoDe(fixtura.usuario()));

        assertThat(String.valueOf(dslFixtura.fetchValue(
                        "SELECT estado FROM notificaciones.notificacion WHERE clave_deduplicacion = ?",
                        "H:" + evento + ":CORREO")))
                .isEqualTo("EN_COLA");
        assertThat(filasDeBandeja(usuario)).isEqualTo(1);
        assertThat(canalDeLaFila(usuario)).isEqualTo("PUSH");
    }

    @Test
    @DisplayName(
            "reintento · Dado un hecho despachado canal por canal (como AvisosConsultados) · Cuando el mismo hecho se procesa dos veces · Entonces sigue habiendo UNA fila y un envio por canal")
    void elReintentoNoDuplica() {
        UUID usuario = fixtura.usuario();
        UUID evento = evento("PUSH>CORREO");
        canalesViables(usuario, evento, List.of("IN_APP", "PUSH"));
        String hecho = "GRUPO_COMPLETO:" + UUID.randomUUID() + ":" + usuario + ":";

        var primera = despacharHecho(evento, usuario, hecho, List.of("IN_APP", "PUSH"));
        var segunda = despacharHecho(evento, usuario, hecho, List.of("IN_APP", "PUSH"));

        assertThat(primera).extracting(SalidaDespacho::estado).containsExactly("ENCOLADA", "ENCOLADA");
        assertThat(segunda).extracting(SalidaDespacho::estado).containsExactly("SUPRIMIDA", "SUPRIMIDA");
        assertThat(filasDeBandeja(usuario)).isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.envio_notificacion"))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "invalido · Dado un hecho cuya clave lleva comodines de LIKE ('_') y otro hecho que los «cumpliria» · Cuando sale el segundo · Entonces cada hecho tiene su fila: el prefijo se compara literal")
    void elPrefijoNoEsUnPatron() {
        UUID usuario = fixtura.usuario();
        UUID evento = evento("PUSH");
        canalesViables(usuario, evento, List.of("IN_APP", "PUSH"));
        String sufijo = UUID.randomUUID().toString().substring(0, 8);

        despacharHecho(evento, usuario, "AX" + sufijo + ":", List.of("IN_APP"));
        despacharHecho(evento, usuario, "A_" + sufijo + ":", List.of("PUSH"));

        assertThat(filasDeBandeja(usuario)).isEqualTo(2);
    }
}
