package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas;
import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.SalidaSolicitud;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRecargasRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H4.S2.M1 · la bandeja de recargas de operacion contra PostgreSQL real y con el rol real de la aplicacion. */
class CU10BandejaDeRecargasTest extends BaseDeBilletera {

    private static final String ESTANDAR = "ESTANDAR";

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private BandejaDeRecargas bandeja() {
        return new BandejaDeRecargas(
                new Datos(dsl),
                new BandejaDeRecargasRepositorio(),
                new CuentaBilleteraRepositorio(),
                Reloj.delSistema());
    }

    private <T> T comoServicio(java.util.function.Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return acto.get();
        });
    }

    private UUID billetera() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", ESTANDAR, "MES", new BigDecimal("10000.00"), null);
        return fixtura.billetera(fixtura.usuario(), ESTANDAR, BigDecimal.ZERO);
    }

    private SalidaSolicitud pedir(UUID cuenta, ContextoSesion ctx, String monto) {
        return transaccion.execute(e -> recargaCU.solicitar(
                new SolicitudDeRecarga(
                        "bandeja-" + UUID.randomUUID(),
                        cuenta,
                        Dinero.de(monto, Moneda.BOB),
                        Dinero.de("0.00", Moneda.BOB),
                        "QR",
                        Optional.empty()),
                ctx));
    }

    @Test
    @DisplayName(
            "Dadas varias recargas pedidas · Cuando operación recorre la bandeja por cursor · Entonces ve cada orden una sola vez, sin saltear ninguna")
    void cursorDeterminista() {
        UUID cuenta = billetera();
        ContextoSesion dueno = contextoDe(fixtura.titular(cuenta));
        List<UUID> creadas = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            creadas.add(pedir(cuenta, dueno, "%d.00".formatted(10 * i)).ordenRecargaId());
        }
        ContextoSesion operador = operadorDe(fixtura.usuario());

        List<UUID> vistas = new ArrayList<>();
        Optional<OffsetDateTime> fecha = Optional.empty();
        Optional<UUID> id = Optional.empty();
        int paginas = 0;
        do {
            var f = fecha;
            var i = id;
            var pagina = comoServicio(() -> bandeja().listar(Optional.of("PENDIENTE"), f, i, 2, operador, "10.0.0.12"));
            // Solo las de esta prueba: la base de la corrida puede traer otras ordenes PENDIENTE.
            pagina.items().stream().map(x -> x.id()).filter(creadas::contains).forEach(vistas::add);
            fecha = pagina.proximoFecha();
            id = pagina.proximoId();
            paginas++;
        } while (id.isPresent() && paginas < 200);

        assertThat(vistas).containsExactlyInAnyOrderElementsOf(creadas).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName(
            "Dadas recargas en distintos estados · Cuando operación filtra por un estado · Entonces ve solo ese estado y cada fila trae su moneda")
    void filtroDeEstado() {
        UUID cuenta = billetera();
        ContextoSesion dueno = contextoDe(fixtura.titular(cuenta));
        UUID pendiente = pedir(cuenta, dueno, "70.00").ordenRecargaId();
        UUID expirada = pedir(cuenta, dueno, "80.00").ordenRecargaId();
        dslFixtura.execute("UPDATE nucleo_financiero.orden_recarga SET estado = 'EXPIRADA' WHERE id = ?", expirada);

        var soloExpiradas = comoServicio(() -> bandeja()
                .listar(
                        Optional.of("EXPIRADA"),
                        Optional.empty(),
                        Optional.empty(),
                        100,
                        operadorDe(fixtura.usuario()),
                        "10.0.0.12"));

        assertThat(soloExpiradas.items()).extracting(x -> x.estado()).containsOnly("EXPIRADA");
        assertThat(soloExpiradas.items())
                .extracting(x -> x.id())
                .contains(expirada)
                .doesNotContain(pendiente);
        assertThat(soloExpiradas.items())
                .allSatisfy(x -> assertThat(x.bruto().moneda()).isEqualTo(Moneda.BOB));
    }

    @Test
    @DisplayName(
            "rls: D9 · Dada una recarga de una persona · Cuando operacion recorre la bandeja · Entonces queda UNA fila de"
                    + " rastro por titular listado, con origen y sin importes; sin origen no se lee y no queda rastro")
    void dejaRastroPorTitularListado() {
        UUID cuenta = billetera();
        UUID titular = fixtura.titular(cuenta);
        ContextoSesion dueno = contextoDe(titular);
        pedir(cuenta, dueno, "91.00");
        pedir(cuenta, dueno, "92.00");
        ContextoSesion operador = operadorDe(fixtura.usuario());

        comoServicio(() -> bandeja()
                .listar(Optional.of("PENDIENTE"), Optional.empty(), Optional.empty(), 200, operador, "10.0.0.12"));

        assertThat(((Number) dslFixtura.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?"
                                        + " AND usuario_afectado_id = ? AND tipo_dato = 'HISTORIAL_PAGOS'",
                                operador.usuarioId(),
                                titular))
                        .intValue())
                .isEqualTo(1);
        String fila = (String) dslFixtura.fetchValue(
                "SELECT string_agg(row_to_json(r)::text, ' ') FROM comun.registro_acceso_datos r"
                        + " WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                operador.usuarioId(),
                titular);
        assertThat(fila).contains("10.0.0.12").contains("CU-10").doesNotContain("91.00");

        ContextoSesion otro = operadorDe(fixtura.usuario());
        assertThatThrownBy(() -> comoServicio(() -> bandeja()
                        .listar(Optional.of("PENDIENTE"), Optional.empty(), Optional.empty(), 200, otro, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(((Number) dslFixtura.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                                otro.usuarioId()))
                        .intValue())
                .isZero();
    }

    @Test
    @DisplayName("rechaza el cursor a medias y el estado inexistente con AP-CU10-10, sin tocar la base")
    void entradasInvalidas() {
        ContextoSesion operador = operadorDe(fixtura.usuario());

        assertThatThrownBy(() -> bandeja()
                        .listar(
                                Optional.empty(),
                                Optional.of(OffsetDateTime.now()),
                                Optional.empty(),
                                10,
                                operador,
                                "10.0.0.12"))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("cursor");
        assertThatThrownBy(() -> bandeja()
                        .listar(
                                Optional.of("INVENTADO'; --"),
                                Optional.empty(),
                                Optional.empty(),
                                10,
                                operador,
                                "10.0.0.12"))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("estado");
    }

    @Test
    @DisplayName(
            "Dada una recarga acreditada con una discrepancia · Cuando operación abre su ficha · Entonces ve el asiento y la discrepancia, y la lectura queda registrada")
    void ficha() {
        UUID cuenta = billetera();
        ContextoSesion dueno = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud orden = pedir(cuenta, dueno, "140.00");
        var acreditada = transaccion.execute(e -> recargaCU.acreditar(
                orden.ordenRecargaId(), ConfirmacionesDePrueba.para(dsl, orden.ordenRecargaId()), dueno));
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.discrepancia_proveedor
                    (id, referencia_tipo, referencia_id, tipo, detalle, huella, correlacion_id, detectada_en)
                VALUES (gen_random_uuid(), 'ORDEN_RECARGA', ?, 'MONTO_DISTINTO', 'sintetico', ?, gen_random_uuid(), now())
                """,
                orden.ordenRecargaId(),
                "h-" + orden.ordenRecargaId());
        ContextoSesion operador = operadorDe(fixtura.usuario());
        int lecturasAntes = contar(
                "SELECT count(*) FROM comun.registro_acceso_datos WHERE justificacion LIKE ?",
                "%" + orden.ordenRecargaId() + "%");

        var vista = comoServicio(() -> bandeja().ficha(orden.ordenRecargaId(), "127.0.0.1", operador));

        assertThat(vista.orden().estado()).isEqualTo("ACREDITADA");
        assertThat(vista.asientoId()).isPresent();
        // H6.S2.M2: las lineas del asiento salen del mayor y cuadran (regla 91.2.1: debe = haber).
        assertThat(vista.lineas()).hasSizeGreaterThanOrEqualTo(2);
        var debe = vista.lineas().stream()
                .map(l -> l.debe().monto())
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        var haber = vista.lineas().stream()
                .map(l -> l.haber().monto())
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        assertThat(debe).isEqualByComparingTo(haber).isEqualByComparingTo("140.00");
        assertThat(vista.discrepancias()).extracting(d -> d.tipo()).containsExactly("MONTO_DISTINTO");
        assertThat(contar(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE justificacion LIKE ?",
                        "%" + orden.ordenRecargaId() + "%"))
                .isEqualTo(lecturasAntes + 1);
        assertThat(acreditada.transaccionId()).isNotNull();
        assertThatThrownBy(() -> comoServicio(() -> bandeja().ficha(UUID.randomUUID(), "127.0.0.1", operador)))
                .isInstanceOf(ConsultarRecarga.RecargaNoEncontrada.class);
    }
}
