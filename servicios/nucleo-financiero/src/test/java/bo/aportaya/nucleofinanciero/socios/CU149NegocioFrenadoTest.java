package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.EnCaminoAlBanco;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio.Aviso;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.RetirosConProveedor;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 84 · de un negocio frenado no sale plata, su saldo no se mueve y nada dice por que. */
class CU149NegocioFrenadoTest extends BaseDeRetiroDeSocio {

    private Resultado avisan(boolean frenado, long version) {
        return avisan(UUID.randomUUID(), frenado, version);
    }

    private Resultado avisan(UUID evento, boolean frenado, long version) {
        return frenos().aplicar(new Aviso(evento, UUID.randomUUID(), socio, new Freno(frenado, version)));
    }

    /** El aviso llega y publicidad contesta lo mismo si se le pregunta. */
    private void frenar(long version) {
        enPublicidad.set(Optional.of(new Freno(true, version)));
        avisan(true, version);
    }

    private void liberar(long version) {
        enPublicidad.set(Optional.of(new Freno(false, version)));
        avisan(false, version);
    }

    private void noSale(String monto, int estado, String codigo) {
        assertThatThrownBy(() -> retirar(monto, UUID.randomUUID().toString()))
                .isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
                    assertThat(e.estado().value()).isEqualTo(estado);
                    assertThat(e.codigo().valor()).isEqualTo(codigo);
                    assertThat(e.getMessage()).doesNotContainPattern("(?i)cumplimiento|lista|coincidencia|fren");
                });
    }

    private int filas(String tabla) {
        return dslFixtura.fetchCount(
                DSL.table(DSL.name("nucleo_financiero", tabla)),
                DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaDelSocio));
    }

    /** Recuerda lo que se le mando; paga siempre que le llega algo. */
    private static final class Proveedor implements ProveedorDeRetiros {
        final List<UUID> enviados = new ArrayList<>();
        /** Lo que pasa en otra replica mientras se espera la respuesta a una consulta. */
        Runnable mientrasConsulta = () -> {};

        @Override
        public boolean habilitado() {
            return true;
        }

        @Override
        public void pedir(Salida salida) {
            enviados.add(salida.clave());
        }

        @Override
        public Optional<Respuesta> consultar(UUID ordenId) {
            mientrasConsulta.run();
            return Optional.empty();
        }
    }

    @Test
    @DisplayName(
            "Dado un negocio con su cuenta en revisión y 1000.00 de ventas · Cuando el ADMIN intenta retirar · Entonces recibe 409 AP-CU149-06, no se retiene nada y el libro no cambia · Y al liberarlo puede retirar todo")
    void frenadoNoRetira() {
        cuentaLista();
        int movimientos = filas("movimiento_billetera");
        frenar(1);

        noSale("100.00", 409, "AP-CU149-06");

        assertThat(filas("orden_retiro")).isZero();
        assertThat(filas("retencion_saldo")).isZero();
        assertThat(filas("movimiento_billetera")).isEqualTo(movimientos);
        assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("0.00");
        assertThat(billetera().enRevision().orElseThrow().monto()).isEqualByComparingTo("1000.00");

        liberar(2);
        assertThat(billetera().enRevision()).isEmpty();
        assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("1000.00");
        retirar("1000.00", UUID.randomUUID().toString());
    }

    @Test
    @DisplayName("cuadre · lo que cobra mientras está en revisión entra al libro y queda retenido hasta liberarlo")
    void loCobradoQuedaRetenido() {
        frenar(1);
        UUID persona = usuario();
        ventaLiberada(persona, billetera(persona, "500.00"), socio, "250.00");

        assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("0.00");
        assertThat(billetera().enRevision().orElseThrow().monto()).isEqualByComparingTo("1250.00");
        assertThat(saldoDelLibro(cuentaDelSocio)).isEqualByComparingTo("1250.00");
    }

    @Test
    @DisplayName("rechaza · el aviso no llegó pero publicidad dice que está frenado; si no contesta, tampoco sale")
    void sinAviso() {
        cuentaLista();
        enPublicidad.set(Optional.of(new Freno(true, 3)));
        noSale("100.00", 409, "AP-CU149-06");

        enPublicidad.set(Optional.empty());
        noSale("100.00", 503, "AP-CU149-07");
        assertThat(filas("orden_retiro")).isZero();
    }

    @Test
    @DisplayName(
            "reintento · vale la versión más alta: el aviso repetido, el tardío y la respuesta vieja no cambian nada")
    void versiones() {
        cuentaLista();
        UUID evento = UUID.randomUUID();
        assertThat(avisan(evento, true, 5)).isEqualTo(Resultado.ANOTADO);
        assertThat(avisan(evento, true, 5)).isEqualTo(Resultado.DUPLICADO);
        assertThat(avisan(false, 4)).isEqualTo(Resultado.SIN_CAMBIO);

        // Publicidad contesto antes de frenarlo y el aviso llego primero.
        enPublicidad.set(Optional.of(new Freno(false, 4)));
        noSale("100.00", 409, "AP-CU149-06");

        assertThat(avisan(false, 9)).isEqualTo(Resultado.ANOTADO);
        retirar("100.00", UUID.randomUUID().toString());
    }

    @Test
    @DisplayName("compensa · un retiro pedido antes del freno no se manda; espera y sale al liberarlo")
    void yaPedido() {
        cuentaLista();
        String clave = UUID.randomUUID().toString();
        UUID orden = retirar("300.00", clave).salida().ordenRetiroId();
        var banco = new Proveedor();
        var despacho = DespachoDeSocios.despacho(retiroCU, banco, frenos());
        frenar(1);

        assertThatThrownBy(() -> despacho.despachar(orden, sistema)).hasMessageContaining("en revision");
        enPublicidad.set(Optional.empty());
        assertThatThrownBy(() -> despacho.despachar(orden, sistema)).isInstanceOf(ErrorDeSocio.class);
        assertThat(banco.enviados).isEmpty();
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");
        assertThat(retirar("300.00", clave).salida().ordenRetiroId())
                .as("repetir el pedido devuelve la orden, aunque este frenado")
                .isEqualTo(orden);

        liberar(2);
        despacho.despachar(orden, sistema);
        assertThat(banco.enviados).containsExactly(orden);
        assertThat(estadoDe(orden)).isEqualTo("EN_PROCESO");
    }

    @Test
    @DisplayName("compensa · el freno se mira antes de cada envío, también al reintentar: no se manda hasta liberarlo")
    void alReintentar() {
        cuentaLista();
        UUID orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        var banco = new Proveedor();
        var despacho = DespachoDeSocios.despacho(retiroCU, banco, frenos());
        dslFixtura.execute("UPDATE nucleo_financiero.orden_retiro SET estado = 'EN_PROCESO' WHERE id = ?", orden);
        frenar(1);

        assertThatThrownBy(() -> despacho.despachar(orden, sistema)).hasMessageContaining("en revision");
        enPublicidad.set(Optional.empty());
        assertThatThrownBy(() -> despacho.despachar(orden, sistema)).isInstanceOf(ErrorDeSocio.class);
        assertThat(banco.enviados).isEmpty();

        liberar(2);
        despacho.despachar(orden, sistema);
        assertThat(banco.enviados).containsExactly(orden);
    }

    @Test
    @DisplayName(
            "concurrencia · una réplica la ve AUTORIZADA, otra la pone en camino y se cae, y llega el freno: la primera no la manda")
    void frenoEntreDosReplicas() {
        cuentaLista();
        UUID orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        var banco = new Proveedor();
        var primera = new AtomicBoolean(true);
        var frenos = frenosSegun(() -> {
            // La respuesta «libre» salio antes del freno; mientras viajaba, la otra replica la puso en camino y llego
            // el aviso.
            if (primera.getAndSet(false)) {
                EnCaminoAlBanco.dejar(dslFixtura, orden);
                avisan(true, 5);
            }
            return Optional.of(new Freno(false, 4));
        });

        assertThatThrownBy(
                        () -> DespachoDeSocios.despacho(retiroCU, banco, frenos).despachar(orden, sistema))
                .hasMessageContaining("en revision");

        assertThat(banco.enviados).isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza · lo último anotado es «libre» pero publicidad no contesta: no sale ni el pedido ni lo ya pedido")
    void libreAnotadoYSinRespuesta() {
        cuentaLista();
        UUID orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        var banco = new Proveedor();
        var despacho = DespachoDeSocios.despacho(retiroCU, banco, frenos());
        liberar(1);
        enPublicidad.set(Optional.empty());

        noSale("100.00", 503, "AP-CU149-07");
        for (String estado : List.of("AUTORIZADA", "EN_PROCESO")) {
            dslFixtura.execute("UPDATE nucleo_financiero.orden_retiro SET estado = ? WHERE id = ?", estado, orden);
            assertThatThrownBy(() -> despacho.despachar(orden, sistema))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU149-07"));
            assertThat(estadoDe(orden)).isEqualTo(estado);
        }
        assertThat(banco.enviados).isEmpty();
    }

    @Test
    @DisplayName("concurrencia · otra réplica cierra la orden justo antes del envío: no se vuelve a pedir")
    void otraReplicaLaCierra() {
        cuentaLista();
        UUID orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        var banco = new Proveedor();
        banco.mientrasConsulta = () -> {
            if (!"PAGADA".equals(estadoDe(orden))) {
                transaccion.executeWithoutResult(t -> retiroCU.confirmarPago(orden, sistema));
            }
        };

        var resultado = DespachoDeSocios.despacho(retiroCU, banco, frenos()).despachar(orden, sistema);

        assertThat(resultado.desenlace()).isEqualTo(RetirosConProveedor.Desenlace.PAGADO);
        assertThat(banco.enviados).isEmpty();
        assertThat(saldoDelLibro(cuentaDelSocio)).isEqualByComparingTo("700.00");
    }

    @Test
    @DisplayName("concurrencia · el freno y el despacho a la vez: o se mandó antes del freno, o no se manda")
    void frenoYDespachoALaVez() {
        cuentaLista();
        // Diez vueltas son diez retiros: aca no se mira cuantos admite el dia.
        dslFixtura.execute(
                "UPDATE catalogo.limite_operativo_billetera SET cantidad_maxima = NULL WHERE id = ANY (?)",
                (Object) limitesInsertados.toArray(UUID[]::new));
        long version = 0;
        for (int vuelta = 0; vuelta < 10; vuelta++) {
            UUID orden = retirar("10.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
            var banco = new Proveedor();
            var despacho =
                    DespachoDeSocios.despacho(retiroCU, banco, frenosSegun(() -> Optional.of(new Freno(false, 0))));
            long frena = ++version;
            var freno = CompletableFuture.supplyAsync(() -> {
                avisan(true, frena);
                return estadoDe(orden);
            });
            try {
                despacho.despachar(orden, sistema);
            } catch (ErrorDeSocio enRevision) {
                assertThat(banco.enviados).isEmpty();
            }
            // Lo que era cuando el freno quedo escrito es lo que es: despues del freno ninguna orden se pone en camino.
            assertThat(freno.join()).isEqualTo(estadoDe(orden));
            assertThat(banco.enviados).hasSize("EN_PROCESO".equals(estadoDe(orden)) ? 1 : 0);
            liberar(++version);
        }
    }
}
