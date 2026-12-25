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
 * R12-05, R12-08 y R12-15 (REV-12) · los canales de un mismo hecho, al confirmarse: aislados entre si (un canal sin
 * plantilla no tumba a los demas) y respetando el catalogo (un solo canal externo a la vez, el primero viable de
 * {@code cadena_respaldo}). R12-15: el siguiente de la cadena espera en {@code CREADA} y se decide al ENTREGAR (CU-83):
 * sobra si el primero salio, se confirma si el primero fue a la cola muerta. PostgreSQL real.
 */
class CU80CanalesTest extends BaseDeNotificaciones {

    private static final String CUERPO = "Hola {{nombre}}.";

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
        adaptador.reiniciar();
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

    /** PUSH y CORREO viables, la cadena PUSH>CORREO, y el hecho confirmado. */
    private UUID hechoConCadena(UUID usuario) {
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
        prepararYConfirmar(evento, usuario, List.of("CORREO", "PUSH", "IN_APP"));
        return evento;
    }

    private String estadoDe(UUID evento, String canal) {
        return String.valueOf(dslFixtura.fetchValue(
                "SELECT estado FROM notificaciones.notificacion WHERE clave_deduplicacion = ?",
                "H:" + evento + ":" + canal));
    }

    private void despacharLote() {
        loteCU.ejecutar(new EntradaLote("TRANSACCIONAL", 10), contextoDe(fixtura.usuario()));
    }

    @Test
    @DisplayName(
            "rechaza el respaldo antes de tiempo: Dado PUSH y CORREO viables y la cadena PUSH>CORREO · Cuando se confirma (y se vuelve a confirmar) · Entonces sale la bandeja y SOLO PUSH; CORREO espera en CREADA a ver si PUSH se entrega")
    void respetaLaCadenaDeRespaldo() {
        UUID usuario = fixtura.usuario();
        UUID evento = hechoConCadena(usuario);

        assertThat(envios("IN_APP")).isEqualTo(1);
        assertThat(envios("PUSH")).isEqualTo(1);
        assertThat(envios("CORREO")).isZero();
        assertThat(estadoDe(evento, "CORREO")).isEqualTo("CREADA");
        // Limite: una segunda confirmacion del mismo hecho (aplicado re-emitido) con PUSH en curso no larga CORREO.
        var otra = transaccion.execute(e -> despachoCU.confirmarEn(dsl, "H:" + evento + ":", contextoDe(usuario)));
        assertThat(otra).singleElement().satisfies(s -> assertThat(s.motivoNoEnvio())
                .isEqualTo("Respaldo en espera de la entrega por PUSH."));
        assertThat(envios("CORREO")).isZero();
    }

    @Test
    @DisplayName(
            "rechaza el respaldo innecesario: Dado PUSH en curso y CORREO de respaldo · Cuando CU-83 entrega el PUSH · Entonces CORREO queda SUPRIMIDA con «Respaldo no necesario» y no se envia")
    void siElPrimeroSaleElRespaldoSobra() {
        UUID usuario = fixtura.usuario();
        UUID evento = hechoConCadena(usuario);

        despacharLote();

        assertThat(
                        contar(
                                "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE canal = 'PUSH' AND estado = 'ENVIADO'"))
                .isEqualTo(1);
        assertThat(estadoDe(evento, "CORREO")).isEqualTo("SUPRIMIDA");
        assertThat(envios("CORREO")).isZero();
        assertThat(
                        contar(
                                """
                        SELECT count(*)::int FROM notificaciones.evento_dominio
                         WHERE tipo = 'notificaciones.notificacion_suprimida'
                           AND payload->>'motivo' = 'Respaldo no necesario: el aviso ya salio por PUSH.'
                        """))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento por el respaldo: Dado PUSH en curso y CORREO de respaldo · Cuando el PUSH agota sus intentos y va a la cola muerta · Entonces su aviso queda FALLIDA, CORREO entra a la cola y CU-83 lo entrega")
    void siElPrimeroVaALaColaMuertaSaleElRespaldo() {
        UUID usuario = fixtura.usuario();
        UUID evento = hechoConCadena(usuario);
        // Un solo intento para el PUSH (sintetico): el primer rechazo del proveedor lo lleva a la cola muerta.
        dslFixtura.execute("UPDATE notificaciones.envio_notificacion SET max_intentos = 1 WHERE canal = 'PUSH'");
        adaptador.proveedoresQueFallan = Set.of("PUSH_CANALES");

        despacharLote();

        assertThat(
                        contar(
                                "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE canal = 'PUSH' AND estado = 'FALLIDO'"))
                .isEqualTo(1);
        assertThat(estadoDe(evento, "PUSH")).isEqualTo("FALLIDA");
        assertThat(estadoDe(evento, "CORREO")).isEqualTo("EN_COLA");
        assertThat(
                        contar(
                                """
                        SELECT count(*)::int FROM notificaciones.cola_envio c
                          JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id WHERE e.canal = 'CORREO'
                        """))
                .isEqualTo(1);

        despacharLote();

        assertThat(
                        contar(
                                "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE canal = 'CORREO' AND estado = 'ENVIADO'"))
                .isEqualTo(1);
        // La bandeja salio una sola vez: el respaldo es del canal externo, no un segundo aviso.
        assertThat(envios("IN_APP")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza el respaldo sin canal: Dado PUSH en curso y CORREO de respaldo SIN canal verificado · Cuando el PUSH va a la cola muerta · Entonces CORREO queda SUPRIMIDA con su motivo y no se encola nada")
    void siElRespaldoNoPasaLasPuertasNoSale() {
        UUID usuario = fixtura.usuario();
        UUID evento = hechoConCadena(usuario);
        dslFixtura.execute(
                "UPDATE notificaciones.canal_vinculado SET estado = 'NO_ALCANZABLE' WHERE usuario_id = ? AND tipo = 'CORREO'",
                usuario);
        dslFixtura.execute("UPDATE notificaciones.envio_notificacion SET max_intentos = 1 WHERE canal = 'PUSH'");
        adaptador.proveedoresQueFallan = Set.of("PUSH_CANALES");

        despacharLote();

        assertThat(estadoDe(evento, "PUSH")).isEqualTo("FALLIDA");
        assertThat(estadoDe(evento, "CORREO")).isEqualTo("SUPRIMIDA");
        assertThat(envios("CORREO")).isZero();
    }

    @Test
    @DisplayName(
            "reintento agotado sin respaldo (R12-21a): Dado un hecho cuya cadena es solo PUSH · Cuando el PUSH va a la cola muerta · Entonces su aviso queda FALLIDA (no EN_COLA para siempre) y no se encola nada mas")
    void sinRespaldoElQueVaALaColaMuertaQuedaFallida() {
        UUID usuario = fixtura.usuario();
        UUID evento = evento("PUSH");
        for (String canal : List.of("IN_APP", "PUSH")) {
            fixtura.plantilla("PL-" + canal, evento, canal, CUERPO);
        }
        fixtura.canalVerificado(usuario, "PUSH", "token-push-sintetico");
        fixtura.proveedor("BANDEJA_CANALES", "IN_APP", 1, BigDecimal.ZERO, 100, true);
        fixtura.proveedor("PUSH_CANALES", "PUSH", 2, BigDecimal.ZERO, 100, true);
        prepararYConfirmar(evento, usuario, List.of("IN_APP", "PUSH"));
        dslFixtura.execute("UPDATE notificaciones.envio_notificacion SET max_intentos = 1 WHERE canal = 'PUSH'");
        adaptador.proveedoresQueFallan = Set.of("PUSH_CANALES");

        despacharLote();

        assertThat(estadoDe(evento, "PUSH")).isEqualTo("FALLIDA");
        assertThat(envios("PUSH")).isEqualTo(1);
        assertThat(envios("CORREO")).isZero();
    }

    @Test
    @DisplayName(
            "reintento por el respaldo con la traza del cobro (R12-21b): Dado PUSH en curso y CORREO de respaldo, preparados con la traza del cobro · Cuando CU-83 (con la traza de SU lote) manda el PUSH a la cola muerta · Entonces el notificacion_encolada del CORREO lleva el correlation_id del cobro, no el del lote")
    void elRespaldoConfirmadoLlevaLaTrazaDelHecho() {
        UUID usuario = fixtura.usuario();
        UUID evento = hechoConCadena(usuario);
        UUID trazaDelCobro = UUID.fromString(String.valueOf(dslFixtura.fetchValue(
                "SELECT correlation_id FROM notificaciones.notificacion WHERE clave_deduplicacion = ?",
                "H:" + evento + ":CORREO")));
        assertThat(trazaDelCobro).isNotNull();
        dslFixtura.execute("UPDATE notificaciones.envio_notificacion SET max_intentos = 1 WHERE canal = 'PUSH'");
        adaptador.proveedoresQueFallan = Set.of("PUSH_CANALES");

        despacharLote();

        assertThat(estadoDe(evento, "CORREO")).isEqualTo("EN_COLA");
        assertThat(dslFixtura
                        .fetch(
                                """
                        SELECT d.correlation_id FROM notificaciones.evento_dominio d
                          JOIN notificaciones.notificacion n ON n.id = d.agregado_id
                         WHERE d.tipo = 'notificaciones.notificacion_encolada' AND n.clave_deduplicacion = ?
                        """,
                                "H:" + evento + ":CORREO")
                        .getValues(0, UUID.class))
                .containsExactly(trazaDelCobro);
    }
}
