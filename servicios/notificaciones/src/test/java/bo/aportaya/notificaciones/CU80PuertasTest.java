package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteCobrado;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.SalidaDespacho;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-42 · las puertas nuevas de CU-80 (proveedor por canal, canal verificado con su envio, particion) y los avisos
 * preparados que no pasan las puertas al confirmarse. PostgreSQL real.
 */
class CU80PuertasTest extends BaseDeNotificaciones {

    private static final String CUERPO = "Hola {{nombre}}.";

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private SalidaDespacho despachar(UUID evento, UUID usuario, String canal, String plantilla, Map<String, String> v) {
        return transaccion.execute(e -> despachoCU.ejecutar(
                new EntradaDespacho(evento, usuario, canal, plantilla, v, false, "clave-" + UUID.randomUUID()),
                contextoDe(usuario)));
    }

    @Test
    @DisplayName(
            "rls: Dado un PUSH verificado y un proveedor PUSH activo · Cuando se despacha un aviso de SEGURIDAD · Entonces el envio lleva el canal vinculado, su identificador y cae en la particion OBLIGATORIO")
    void pushVerificadoConProveedor() {
        UUID usuario = fixtura.usuario();
        UUID evento = fixtura.evento("seguridad.prueba", "SEGURIDAD", true, "CRITICA");
        UUID canal = fixtura.canalVerificado(usuario, "PUSH", "token-push-sintetico");
        fixtura.plantilla("PL-PUSH", evento, "PUSH", CUERPO);
        fixtura.proveedor("PUSH_PRUEBA", "PUSH", 2, new BigDecimal("0.0100"), 100, true);

        // Con el rol y los privilegios de produccion (svc_notificaciones): de ahi el prefijo «rls».
        SalidaDespacho salida = transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_notificaciones");
            return despachoCU.ejecutar(
                    new EntradaDespacho(
                            evento, usuario, "PUSH", "PL-PUSH", Map.of("nombre", "Ana"), false, "clave-push"),
                    contextoDe(usuario));
        });

        assertThat(salida.estado()).isEqualTo("ENCOLADA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.envio_notificacion e
                          JOIN notificaciones.cola_envio c ON c.envio_id = e.id
                         WHERE e.id = ? AND e.canal_vinculado_id = ? AND e.destinatario = 'token-push-sintetico'
                           AND e.costo = 0.0100 AND e.moneda = 'BOB' AND c.particion = 'OBLIGATORIO'
                        """,
                        salida.envioId(),
                        canal))
                .isEqualTo(1);
        // D-15 (Pablo, 2026-12-03, «siempre en bandeja»): todo aviso que sale deja su fila en la bandeja, tambien el
        // que
        // sale solo por PUSH. Antes (B-42) esta prueba exigia CERO filas («la bandeja es solo del canal IN_APP»); esa
        // regla la reemplazo la decision de negocio, y la prueba afirma ahora lo decidido: UNA fila, la de este aviso.
        assertThat(contar("SELECT count(*)::int FROM notificaciones.bandeja_entrada"))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE notificacion_id = ? AND usuario_id = ?",
                        salida.notificacionId(),
                        usuario))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza sin proveedor: Dado un CORREO verificado sin proveedor activo · Cuando se despacha · Entonces no sale, con su motivo, y no queda notificacion")
    void sinProveedorNoSale() {
        UUID usuario = fixtura.usuario();
        UUID evento = fixtura.evento("aporte.prueba", "TRANSACCIONAL", true, "ALTA");
        fixtura.canalVerificado(usuario, "CORREO", "sintetico@ejemplo.invalid");
        fixtura.plantilla("PL-CORREO", evento, "CORREO", CUERPO);
        fixtura.proveedor("CORREO_APAGADO", "CORREO", 3, new BigDecimal("0.0200"), 100, false);

        SalidaDespacho salida = despachar(evento, usuario, "CORREO", "PL-CORREO", Map.of("nombre", "Ana"));

        assertThat(salida.estado()).isEqualTo("SUPRIMIDA");
        assertThat(salida.motivoNoEnvio()).contains("No hay proveedor activo para el canal CORREO");
        assertThat(contar("SELECT count(*)::int FROM notificaciones.notificacion"))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza variable faltante: Dada una plantilla que pide una variable que no llego · Cuando se despacha · Entonces se rechaza y no se escribe nada")
    void variableFaltante() {
        UUID usuario = fixtura.usuario();
        UUID evento = fixtura.evento("aporte.prueba", "TRANSACCIONAL", true, "ALTA");
        fixtura.plantilla("PL-IN", evento, "IN_APP", CUERPO);
        fixtura.proveedor("BANDEJA_PUERTAS", "IN_APP", 1, new BigDecimal("0.0000"), 100, true);

        assertThatThrownBy(() -> despachar(evento, usuario, "IN_APP", "PL-IN", Map.of()))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("nombre");
        assertThat(contar("SELECT count(*)::int FROM notificaciones.notificacion"))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza al confirmar: Dado un aviso preparado por un canal no verificado · Cuando se confirma · Entonces queda SUPRIMIDA y no hay envio")
    void preparadoQueNoPasaLasPuertas() {
        UUID usuario = fixtura.usuario();
        UUID evento = fixtura.evento("aporte.prueba", "TRANSACCIONAL", true, "ALTA");
        fixtura.plantilla("PL-CORREO", evento, "CORREO", CUERPO);
        ContextoSesion ctx = contextoDe(usuario);
        var entrada = new EntradaDespacho(
                evento, usuario, "CORREO", "PL-CORREO", Map.of("nombre", "Ana"), false, "H:1:CORREO");

        transaccion.execute(e -> despachoCU.prepararEn(dsl, entrada, ctx));
        var salidas = transaccion.execute(e -> despachoCU.confirmarEn(dsl, "H:1:", ctx));

        assertThat(salidas).singleElement().satisfies(s -> assertThat(s.estado())
                .isEqualTo("SUPRIMIDA"));
        assertThat(contar("SELECT count(*)::int FROM notificaciones.notificacion WHERE estado = 'SUPRIMIDA'"))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.envio_notificacion"))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza la preparacion: Dado alguien dado de baja de una categoria no obligatoria · Cuando se prepara un aviso de esa categoria · Entonces ni se prepara")
    void noSePreparaParaQuienSeDioDeBaja() {
        UUID usuario = fixtura.usuario();
        UUID evento = fixtura.evento("promo.prueba", "COMERCIAL", false, "BAJA");
        fixtura.canalVerificado(usuario, "CORREO", "baja@ejemplo.invalid");
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.lista_supresion
                    (id, identificador, canal, motivo, categoria, activa, agregado_en, permanente)
                VALUES (gen_random_uuid(), 'baja@ejemplo.invalid', 'CORREO', 'QUEJA_SPAM', 'COMERCIAL', true, now(), false)
                """);
        var entrada = new EntradaDespacho(evento, usuario, "IN_APP", "PL", Map.of(), false, "H:2:IN_APP");

        Optional<UUID> preparado = transaccion.execute(e -> despachoCU.prepararEn(dsl, entrada, contextoDe(usuario)));

        assertThat(preparado).isEmpty();
        assertThat(contar("SELECT count(*)::int FROM notificaciones.notificacion"))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza sin catalogo: Dado un catalogo sin APORTE_ACREDITADO · Cuando llega un cobro · Entonces falla para reintento y no marca el evento consumido")
    void sinEventoEnElCatalogo() {
        UUID usuario = fixtura.usuario();
        UUID idEvento = UUID.randomUUID();

        assertThatThrownBy(() -> transaccion.execute(e -> avisosDelCiclo.alCobrarAporte(
                        new AporteCobrado(
                                idEvento,
                                UUID.randomUUID(),
                                usuario,
                                new BigDecimal("1.00"),
                                "BOB",
                                null,
                                new AvisosDelCiclo.Rotulo("Grupo sintetico", 1)),
                        contextoDe(usuario))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APORTE_ACREDITADO");
        assertThat(contar("SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", idEvento))
                .isZero();
    }
}
