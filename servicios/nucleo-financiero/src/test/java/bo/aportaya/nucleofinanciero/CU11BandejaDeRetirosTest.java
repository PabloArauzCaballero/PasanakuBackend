package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRetiros.Pagina;
import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRetiros.Pedido;
import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-11 · la bandeja de retiros de operacion contra PostgreSQL real y con el rol real de la aplicacion. */
class CU11BandejaDeRetirosTest extends BaseDeBilletera {

    private static final String IP = "10.0.0.12";

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private Pagina listar(Pedido pedido, ContextoSesion operador, String ip) {
        var bandeja = new BandejaDeRetiros(
                new Datos(dsl),
                new BandejaDeRetirosRepositorio(),
                new CuentaBilleteraRepositorio(),
                Reloj.delSistema(),
                Duration.ofMinutes(30));
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return bandeja.listar(pedido, operador, ip);
        });
    }

    private static Pedido pedido(String estado, int limite) {
        return new Pedido(
                Optional.ofNullable(estado), Optional.empty(), Optional.empty(), Optional.empty(), limite);
    }

    private UUID billetera() {
        return fixtura.billetera(fixtura.usuario(), "ESTANDAR", new BigDecimal("1000.00"));
    }

    private UUID retiro(UUID cuenta, String estado, int haceMinutos) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.orden_retiro
                    (id, cuenta_billetera_id, instrumento_destino_id, monto_solicitado, costo_retiro, monto_neto, moneda,
                     estado, clave_idempotencia, mfa_verificado, solicitada_en, solicitada_por, pagada_en)
                VALUES (?, ?, ?, 100.00, 5.00, 95.00, 'BOB', ?, ?, true, now() - make_interval(mins => ?), ?,
                        CASE WHEN ? = 'PAGADA' THEN now() END)
                """,
                id,
                cuenta,
                custodia.instrumentoDestino(fixtura.titular(cuenta), true, true, null),
                estado,
                "bandeja-" + id,
                haceMinutos,
                fixtura.titular(cuenta),
                estado);
        return id;
    }

    private List<UUID> recorrer(String estado, List<UUID> mias, ContextoSesion operador) {
        List<UUID> vistas = new ArrayList<>();
        Optional<OffsetDateTime> fecha = Optional.empty();
        Optional<UUID> id = Optional.empty();
        int paginas = 0;
        do {
            var pagina =
                    listar(new Pedido(Optional.ofNullable(estado), Optional.empty(), fecha, id, 2), operador, IP);
            // Solo los de esta prueba: la base de la corrida puede traer otros.
            pagina.items().stream().map(x -> x.id()).filter(mias::contains).forEach(vistas::add);
            fecha = pagina.proximoFecha();
            id = pagina.proximoId();
            paginas++;
        } while (id.isPresent() && paginas < 200);
        return vistas;
    }

    @Test
    @DisplayName(
            "Dado un retiro en curso hace dos horas y otro de recién · Cuando operación abre la bandeja · Entonces el viejo está primero y marcado como trabado, y los terminados no aparecen")
    void trabadosArriba() {
        UUID cuenta = billetera();
        UUID reciente = retiro(cuenta, "AUTORIZADA", 1);
        UUID viejo = retiro(cuenta, "EN_PROCESO", 120);
        UUID pagado = retiro(cuenta, "PAGADA", 300);
        ContextoSesion operador = operadorDe(fixtura.usuario());
        int trabadosConElViejo = listar(pedido(null, 100), operador, IP).trabados();

        var items = listar(pedido(null, 100), operador, IP).items().stream()
                .filter(x -> List.of(reciente, viejo, pagado).contains(x.id()))
                .toList();

        assertThat(items).extracting(x -> x.id()).containsExactly(viejo, reciente);
        assertThat(items).extracting(x -> x.trabado()).containsExactly(true, false);
        assertThat(items.get(0).neto().monto()).isEqualByComparingTo("95.00");
        assertThat(items.get(0).neto().moneda()).isEqualTo(Moneda.BOB);
        // El conteo es de toda la base, no de la pagina: no cambia con el limite ni con el filtro.
        assertThat(trabadosConElViejo).isPositive();
        assertThat(listar(pedido("PAGADA", 1), operador, IP).trabados()).isEqualTo(trabadosConElViejo);
    }

    @Test
    @DisplayName(
            "Dados varios retiros, dos pedidos en el mismo instante · Cuando operación recorre la bandeja por cursor · Entonces ve cada uno una sola vez, en los dos sentidos")
    void cursorDeterminista() {
        UUID cuenta = billetera();
        List<UUID> mias = new ArrayList<>();
        for (int minutos : new int[] {50, 40, 40, 20, 10}) {
            mias.add(retiro(cuenta, "EN_PROCESO", minutos));
        }
        dslFixtura.execute(
                """
                UPDATE nucleo_financiero.orden_retiro SET solicitada_en =
                    (SELECT solicitada_en FROM nucleo_financiero.orden_retiro WHERE id = ?) WHERE id = ?
                """,
                mias.get(1),
                mias.get(2));
        ContextoSesion operador = operadorDe(fixtura.usuario());

        List<UUID> delMasViejo = recorrer(null, mias, operador);
        List<UUID> delMasNuevo = recorrer("TODOS", mias, operador);

        assertThat(delMasViejo).containsExactlyInAnyOrderElementsOf(mias).doesNotHaveDuplicates();
        assertThat(delMasViejo.get(0)).isEqualTo(mias.get(0));
        assertThat(delMasNuevo).containsExactlyElementsOf(delMasViejo.reversed());
    }

    @Test
    @DisplayName(
            "Dados retiros de distinta antigüedad y estado · Cuando operación filtra · Entonces ve solo ese estado y solo los pedidos antes de esa hora")
    void filtros() {
        UUID cuenta = billetera();
        UUID viejo = retiro(cuenta, "EN_PROCESO", 180);
        UUID nuevo = retiro(cuenta, "EN_PROCESO", 5);
        UUID rechazado = retiro(cuenta, "RECHAZADA", 180);
        ContextoSesion operador = operadorDe(fixtura.usuario());

        var viejos = listar(
                new Pedido(
                        Optional.empty(),
                        Optional.of(OffsetDateTime.now().minusHours(2)),
                        Optional.empty(),
                        Optional.empty(),
                        100),
                operador,
                IP);
        var rechazados = listar(pedido("RECHAZADA", 100), operador, IP);

        assertThat(viejos.items()).extracting(x -> x.id()).contains(viejo).doesNotContain(nuevo, rechazado);
        assertThat(rechazados.items()).extracting(x -> x.estado()).containsOnly("RECHAZADA");
        assertThat(rechazados.items()).extracting(x -> x.id()).contains(rechazado);
        // Uno terminado nunca esta trabado, por viejo que sea.
        assertThat(rechazados.items()).noneMatch(x -> x.trabado());
    }

    @Test
    @DisplayName(
            "rls: Dados dos retiros de una persona · Cuando operación los lista · Entonces queda UNA fila de rastro por titular, con origen y sin importes; sin origen no se lee")
    void dejaRastroPorTitular() {
        UUID cuenta = billetera();
        UUID titular = fixtura.titular(cuenta);
        retiro(cuenta, "EN_PROCESO", 90);
        retiro(cuenta, "EN_PROCESO", 80);
        ContextoSesion operador = operadorDe(fixtura.usuario());

        listar(pedido(null, 100), operador, IP);

        var filas = dslFixtura.fetch(
                """
                SELECT row_to_json(r)::text FROM comun.registro_acceso_datos r
                WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND tipo_dato = 'HISTORIAL_PAGOS'
                """,
                operador.usuarioId(),
                titular);
        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).get(0, String.class)).contains(IP, "CU-11", "RETIRO_VER").doesNotContain("95.00");

        ContextoSesion otro = operadorDe(fixtura.usuario());
        assertThatThrownBy(() -> listar(pedido(null, 100), otro, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(contar(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                        otro.usuarioId()))
                .isZero();
    }

    @Test
    @DisplayName("rechaza el cursor a medias y el estado inexistente con AP-CU11-21")
    void entradasInvalidas() {
        ContextoSesion operador = operadorDe(fixtura.usuario());

        assertThatThrownBy(() -> listar(
                        new Pedido(
                                Optional.empty(),
                                Optional.empty(),
                                Optional.of(OffsetDateTime.now()),
                                Optional.empty(),
                                10),
                        operador,
                        IP))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("cursor");
        assertThatThrownBy(() -> listar(pedido("INVENTADO'; --", 10), operador, IP))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("estado");
    }
}
