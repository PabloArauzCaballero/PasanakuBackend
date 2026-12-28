package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos;
import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.AvisosPreviosRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Los avisos de movimientos contra PostgreSQL real, el catalogo sembrado y el rol {@code svc_notificaciones}. */
abstract class BaseDeMovimientos extends BaseDeAvisosDelCiclo {

    /** Las tres de la manana en Bolivia: fuera de toda ventana de envio. */
    protected static final Instant DE_NOCHE = Instant.parse("2026-12-25T07:00:00Z");

    protected AvisosDeMovimientos movimientos;

    @BeforeEach
    void armarMovimientos() {
        Datos datos = new Datos(dsl);
        var notificaciones = new NotificacionRepositorio();
        Reloj reloj = () -> DE_NOCHE;
        var cu80 = new CU80DespacharNotificacion(
                datos,
                notificaciones,
                new SupresionRepositorio(),
                despachoDeAviso,
                reloj,
                new VentanaDeEnvio(LocalTime.of(8, 0), LocalTime.of(20, 0)));
        movimientos = new AvisosDeMovimientos(
                datos,
                notificaciones,
                cu80,
                new AvisosPreviosRepositorio(),
                reloj,
                "notificaciones",
                Duration.ofHours(24),
                40);
    }

    protected Resultado llega(String tema, UUID evento, UUID agregado, Instant cuando, String cuerpo) {
        var movimiento = MovimientosDeEnsayo.leer(tema, evento, agregado, cuando, cuerpo);
        return comoServicio(() -> movimientos.avisar(movimiento, sistema()));
    }

    protected Resultado llegaResolucion(String tema, UUID agregado, String cuerpo) {
        var movimiento = MovimientosDeEnsayo.leerResolucion(tema, UUID.randomUUID(), agregado, DE_NOCHE, cuerpo);
        return comoServicio(() -> movimientos.avisar(movimiento, sistema()));
    }

    protected static String dinero(String titular, UUID persona) {
        return "{\"titularTipo\":\"PERSONA\",\"%s\":\"%s\",\"transaccionId\":\"%s\",\"monto\":\"400.00\",\"moneda\":\"BOB\",\"motivo\":\"PROVEEDOR_RECHAZO\"}"
                .formatted(titular, persona, UUID.randomUUID());
    }

    protected static String compra(UUID compra, String hecho, UUID comprador, UUID negocio) {
        return """
                {"compraId":"%s","socioId":"%s","compradorId":"%s","destinatariosDelNegocio":["%s"],"hecho":"%s",
                 "version":1,"ocurridoEn":"2026-12-25T06:59:00Z"}
                """
                .formatted(compra, UUID.randomUUID(), comprador, negocio, hecho);
    }

    /** Un telefono vinculado y un proveedor de push activo: el aviso puede salir de verdad. */
    protected UUID personaConTelefono() {
        UUID persona = fixtura.usuario();
        fixtura.canalVerificado(persona, "PUSH", "token-" + persona);
        return persona;
    }

    protected void proveedorDePush() {
        fixtura.proveedor("PUSH_DE_PRUEBA", "PUSH", 1, new BigDecimal("0.00"), 100, true);
    }

    /** Lo que esa persona tiene en su centro de avisos, de lo mas viejo a lo mas nuevo. */
    protected java.util.List<String> bandeja(UUID persona) {
        return dslFixtura
                .fetch(
                        "SELECT titulo || ' | ' || resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ? ORDER BY titulo",
                        persona)
                .getValues(0, String.class);
    }

    protected int enviosPorPush(UUID persona) {
        return contar(
                """
                SELECT count(*)::int FROM notificaciones.cola_envio c
                  JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                  JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                 WHERE n.usuario_id = ? AND e.canal = 'PUSH' AND n.estado = 'EN_COLA'
                   AND c.disponible_en = ?::timestamptz
                """,
                persona,
                DE_NOCHE.toString());
    }

    /** Para leer un rojo: en que quedo cada canal de esa persona y por que. */
    protected String estados(UUID persona) {
        return dslFixtura
                        .fetch(
                                "SELECT clave_deduplicacion, estado FROM notificaciones.notificacion WHERE usuario_id = ?",
                                persona)
                        .format()
                + dslFixtura
                        .fetch("SELECT payload->>'canal', payload->>'motivo' FROM notificaciones.evento_dominio")
                        .format();
    }
}
