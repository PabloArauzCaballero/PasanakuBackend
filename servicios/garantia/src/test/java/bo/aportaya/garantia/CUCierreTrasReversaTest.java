package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AnotarElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.CierreDelFondoDelModeloA;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Vuelta;
import bo.aportaya.garantia.aplicacion.ResolverPartidasAAclarar;
import bo.aportaya.garantia.dominio.puertos.CriterioDeResiduo;
import bo.aportaya.garantia.infraestructura.AporteDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.CierreDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaDeLaCuotaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.PasosDePartidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Modelo A · que hace el cierre despues de revertir un cobro cuya partida ya se devolvio. El mayor es un doble que dice
 * lo que quedaria en el libro; datos sinteticos.
 */
class CUCierreTrasReversaTest extends BaseDeCobertura {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName("cuadre: con una reposicion devuelta y reversada el cierre se frena y no devuelve nada")
    void reposicion() {
        Caso c = caso("200.00");
        cubrir(cuota(c, "50.00", 1));
        UUID cobro = UUID.randomUUID();
        var vuelta = new Vuelta(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.obligacion(),
                cobro,
                c.participante(),
                Dinero.de("80.00", Moneda.BOB));
        transaccion.execute(t -> reintegros().reposicion(vuelta));
        devolverLaPartida(cobro);
        reversar(cobro);

        // En el libro: entraron 80, salieron 30 a la persona y la reversa saca los 80. Quedan 30 menos que en el fondo.
        assertThatThrownBy(() -> cierre("120.00").cerrar(c.grupo(), UUID.randomUUID()))
                .hasMessageContaining("El fondo no cuadra: libro 120.00, billetera 150.00");

        assertThat(devoluciones(c)).isZero();
    }

    @Test
    @DisplayName("limite: un aporte devuelto y reversado llega a un fondo ya cerrado, que no tiene cierre que frenar")
    void aporte() {
        Caso c = caso("200.00");
        assertThat(cierre("200.00").cerrar(c.grupo(), UUID.randomUUID()).resultado())
                .isEqualTo(CierreDelFondoDelModeloA.Resultado.CERRADO);
        int antes = devoluciones(c);
        UUID cobro = UUID.randomUUID();
        var pagado = new AnotarElAporteAlFondo.Pagado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.participante(),
                cobro,
                Dinero.de("30.00", Moneda.BOB));
        transaccion.execute(t -> anotador().anotar(pagado));
        devolverLaPartida(cobro);
        assertThat(reversar(cobro)).isEqualTo(ReintegrarAlFondo.Resultado.REVERTIDO);

        assertThat(cierre("0.00").cerrar(c.grupo(), UUID.randomUUID()).resultado())
                .isEqualTo(CierreDelFondoDelModeloA.Resultado.YA_CERRADO);

        assertThat(devoluciones(c)).isEqualTo(antes);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.movimiento_fondo WHERE clave_idempotencia = ?",
                        "REVERSADA_DEVUELTA|" + cobro))
                .isEqualTo(1);
    }

    private int devoluciones(Caso c) {
        return contar("SELECT count(*) FROM garantia.devolucion_fondo WHERE fondo_id = ?", c.fondo());
    }

    private ReintegrarAlFondo.Resultado reversar(UUID cobro) {
        return transaccion.execute(t -> reintegros().reversar(UUID.randomUUID(), UUID.randomUUID(), cobro));
    }

    private void devolverLaPartida(UUID cobro) {
        UUID partida = dslFixtura
                .fetchOne("SELECT id FROM garantia.movimiento_fondo WHERE clave_idempotencia = ?", "ACLARAR|" + cobro)
                .get(0, UUID.class);
        var resolutor = new ResolverPartidasAAclarar(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new PasosDePartidaRepositorio(),
                new FondoRepositorio(),
                participante -> Optional.of(fixtura.usuario()),
                new Outbox("garantia"),
                Reloj.delSistema());
        resolutor.proponer(partida, "pago de mas", persona("TESORERIA"));
        resolutor.autorizar(partida, "revisado", persona("CONTABILIDAD"));
    }

    private ContextoSesion persona(String rol) {
        return ContextoSesion.de(
                fixtura.usuario(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private CierreDelFondoDelModeloA cierre(String libro) {
        CriterioDeResiduo criterio = (grupo, participantes) -> {
            var orden = participantes.stream().sorted().toList();
            return Optional.of(orden.stream()
                    .collect(Collectors.toMap(p -> p, p -> new CriterioDeResiduo.Criterio(1, orden.indexOf(p) + 1))));
        };
        return new CierreDelFondoDelModeloA(
                new Datos(dsl),
                transaccion,
                new FondoRepositorio(),
                new DeudaRepositorio(),
                new CierreDelFondoRepositorio(),
                (grupo, moneda) -> Optional.of(Dinero.de(new BigDecimal(libro).toPlainString(), moneda)),
                criterio,
                titulares,
                new Outbox("garantia"),
                Reloj.delSistema());
    }

    private AnotarElAporteAlFondo anotador() {
        return new AnotarElAporteAlFondo(
                new Datos(dsl),
                new FondoRepositorio(),
                new AporteDelFondoRepositorio(),
                new DeudaDeLaCuotaRepositorio(),
                Reloj.delSistema());
    }

    private ReintegrarAlFondo reintegros() {
        return new ReintegrarAlFondo(
                new Datos(dsl),
                new DeudaRepositorio(),
                new DeudaDeLaCuotaRepositorio(),
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                anotador());
    }
}
