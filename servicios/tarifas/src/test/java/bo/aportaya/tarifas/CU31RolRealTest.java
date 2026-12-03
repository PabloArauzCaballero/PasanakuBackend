package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaCobro;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaDevengo;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision.SalidaCobro;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJ1-N1 · CU-31 con el ROL REAL del servicio. El resto de la suite conecta como dueno de la base y por eso no ve que
 * {@code svc_tarifas} no tiene UPDATE sobre {@code devengo_comision} (append-only): un {@code SELECT ... FOR UPDATE}
 * ahi es {@code 42501} en produccion. Aca cada transaccion hace {@code SET LOCAL ROLE svc_tarifas} antes del caso de
 * uso, que es lo que pasa en produccion (application.yml: {@code username: svc_tarifas}).
 */
class CU31RolRealTest extends BaseDeTarifas {

    private static final int HILOS = 8;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private record Devengado(UUID devengoId, ContextoSesion ctx) {}

    /** Un devengo DEVENGADO (sin cobro), armado por CU-30 y CU-31 como en {@code CU31Test}. */
    private Devengado devengado() {
        String codigo = "TAR-" + corto();
        UUID tarifario = fixtura.tarifarioVigente(codigo);
        String hecho = "ENTREGA-" + corto();
        UUID hechoId = fixtura.hechoGenerador(hecho);
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                hechoId,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                "10.00",
                "50.00",
                false,
                false);
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        ContextoSesion ctx = contextoDe(usuario);
        UUID cotizacion = transaccion
                .execute(t -> cotizacionCU.cotizar(
                        new EntradaCotizacion(
                                "cot-" + corto(),
                                codigo,
                                hecho,
                                "ENTREGA_FONDO",
                                UUID.randomUUID(),
                                Dinero.de("6000.00", Moneda.BOB),
                                Optional.empty(),
                                Optional.empty(),
                                Optional.empty()),
                        ctx))
                .cotizacionId();
        UUID devengo = transaccion
                .execute(t -> devengoCU.devengar(
                        new EntradaDevengo(
                                "dev-" + corto(),
                                cotizacion,
                                tarifario,
                                "ENTREGA_FONDO",
                                UUID.randomUUID(),
                                usuario,
                                Optional.empty(),
                                Dinero.de("0.00", Moneda.BOB),
                                false),
                        ctx))
                .devengoId();
        return new Devengado(devengo, ctx);
    }

    /** El cobro con el rol de produccion: SET LOCAL ROLE dura lo que la transaccion. */
    private SalidaCobro cobrarComoServicio(Devengado d) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_tarifas");
            return devengoCU.anotarCobro(new EntradaCobro(d.devengoId(), "DEBITO_DE_BILLETERA", true, null), d.ctx());
        });
    }

    private int cobrados(UUID devengo) {
        return contar(
                "SELECT count(*)::int FROM tarifas.cargo_comision WHERE devengo_id = ? AND estado = 'COBRADO'",
                devengo);
    }

    @Test
    @DisplayName("rls: con el rol real svc_tarifas el cobro de la comision se anota, sin 42501 por un candado de fila"
            + " sobre una tabla append-only (EJ1-N1)")
    void cobroConElRolReal() {
        Devengado d = devengado();

        var salida = cobrarComoServicio(d);

        assertThat(salida.estadoDelCargo()).isEqualTo("COBRADO");
        assertThat(cobrados(d.devengoId())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: ocho cobros exitosos simultaneos del mismo devengo con el rol real dejan un solo cargo"
            + " COBRADO (EJ1-N1, R-TAR-19)")
    void cobrosSimultaneosConElRolReal() throws Exception {
        Devengado d = devengado();
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(HILOS);
        List<Throwable> rechazos = new ArrayList<>();
        int exitos = 0;
        try {
            var futuros = new ArrayList<java.util.concurrent.Future<SalidaCobro>>();
            for (int i = 0; i < HILOS; i++) {
                Callable<SalidaCobro> tarea = () -> {
                    largada.await();
                    return cobrarComoServicio(d);
                };
                futuros.add(hilos.submit(tarea));
            }
            largada.countDown();
            for (var f : futuros) {
                try {
                    f.get();
                    exitos++;
                } catch (ExecutionException e) {
                    rechazos.add(e.getCause());
                }
            }
        } finally {
            hilos.shutdown();
        }

        System.out.printf(
                "EJ1-N1 cobros simultaneos: exitos=%d cobrados=%d rechazos=%s%n",
                exitos,
                cobrados(d.devengoId()),
                rechazos.stream().map(r -> raizDe(r)).distinct().toList());
        assertThat(cobrados(d.devengoId())).isEqualTo(1);
        assertThat(exitos).isEqualTo(1);
        // Los otros siete son el rechazo de negocio ("ya tiene un cobro"), no un error de permisos.
        assertThat(rechazos).hasSize(HILOS - 1);
        assertThat(rechazos).allSatisfy(r -> assertThat(raizDe(r)).contains("ya tiene un cobro registrado"));
    }
}
