package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.garantia.aplicacion.CU29DevolverFondo.EntradaDevolucion;
import bo.aportaya.garantia.aplicacion.CierreConReintento;
import bo.aportaya.garantia.aplicacion.CierreDelFondoDelModeloA;
import bo.aportaya.garantia.aplicacion.CierreDelFondoDelModeloA.Resultado;
import bo.aportaya.garantia.consumo.ConsumidorDeCicloDelGrupoKafka;
import bo.aportaya.garantia.dominio.puertos.CriterioDeResiduo;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.infraestructura.CierreDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.CierreFrenadoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Modelo A · el cierre del fondo segun ADR-056 A5, contra PostgreSQL real. Datos sinteticos. */
class CUCierreDelModeloATest extends BaseDeCobertura {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Tres aportantes de 100.00; el primero es quien no pago y el fondo cubrio {@code cubierto} (o nada). */
    private Caso grupo(String cubierto) {
        Caso c = caso("100.00");
        for (int i = 0; i < 2; i++) {
            fixtura.aportarAlFondo(c.fondo(), fixtura.otroParticipante(c.grupo()), "100.00", "300.00");
        }
        dslFixtura.execute(
                "UPDATE garantia.fondo_garantia SET saldo_disponible = 300, total_aportado = 300 WHERE id = ?",
                c.fondo());
        if (cubierto != null) {
            cubrir(cuota(c, cubierto, 1));
        }
        return c;
    }

    private CierreDelFondoDelModeloA cierre(SaldoDelFondoEnElMayor mayor) {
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
                mayor,
                criterio,
                titulares,
                new Outbox("garantia"),
                Reloj.delSistema());
    }

    /** El doble del mayor: dice lo que la prueba le pone. El mayor real se prueba en nucleo-financiero. */
    private static SaldoDelFondoEnElMayor mayorDice(String monto) {
        return (grupo, moneda) -> Optional.of(Dinero.de(monto, Moneda.BOB));
    }

    private CierreConReintento conReintento(String libro) {
        return new CierreConReintento(
                cierre(mayorDice(libro)),
                new CierreFrenadoRepositorio(),
                new Datos(dsl),
                new Outbox("garantia"),
                transaccion.getTransactionManager());
    }

    private CierreDelFondoDelModeloA.Salida cerrar(Caso c, String libro) {
        return cierre(mayorDice(libro)).cerrar(c.grupo(), UUID.randomUUID());
    }

    private List<String> devueltos(Caso c) {
        return dslFixtura
                .fetch(
                        "SELECT monto_a_devolver FROM garantia.devolucion_fondo WHERE fondo_id = ? ORDER BY 1",
                        c.fondo())
                .map(f -> f.get(0, BigDecimal.class).toPlainString());
    }

    private String estado(Caso c) {
        return dslFixtura
                .fetchOne("SELECT estado FROM garantia.fondo_garantia WHERE id = ?", c.fondo())
                .get(0, String.class);
    }

    private BigDecimal debe(Caso c) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT COALESCE(SUM(capital_original - total_abonado), 0) FROM garantia.deuda_participante
                         WHERE participante_id = ?
                        """,
                        c.participante())
                .get(0, BigDecimal.class);
    }

    private int filas(Caso c) {
        return contar("SELECT count(*) FROM garantia.movimiento_fondo WHERE fondo_id = ?", c.fondo())
                + contar("SELECT count(*) FROM garantia.devolucion_fondo WHERE fondo_id = ?", c.fondo())
                + contar("SELECT count(*) FROM garantia.evento_dominio WHERE agregado_id = ?", c.fondo());
    }

    private void imprimirAsientos(String caso, Caso c) {
        dslFixtura
                .fetch(
                        """
                        SELECT tipo, payload -> 'asiento' AS asiento FROM garantia.evento_dominio
                         WHERE payload -> 'asiento' IS NOT NULL AND (agregado_id = ? OR payload ->> 'grupoId' = ?)
                         ORDER BY ocurrido_en, tipo
                        """,
                        c.fondo(),
                        c.grupo().toString())
                .forEach(f -> System.out.println("ASIENTO " + caso + " " + f.get(0) + " " + f.get(1)));
    }

    @Test
    @DisplayName("cuadre: lo cubierto sale de lo que se le iba a devolver al moroso; los demas reciben lo suyo entero")
    void compensaPrimeroAlMoroso() {
        Caso c = grupo("50.00");
        var salida = cerrar(c, "250.00");

        assertThat(salida.resultado()).isEqualTo(Resultado.CERRADO);
        assertThat(devueltos(c)).containsExactly("50.00", "100.00", "100.00");
        assertThat(debe(c)).isEqualByComparingTo("0.00");
        assertThat(saldo(c)).isEqualByComparingTo("0.00");
        assertThat(estado(c)).isEqualTo("CERRADO");
        imprimirAsientos("cubierto-50", c);
        // Lo que nucleo-financiero lee para abonar la billetera de cada persona (pacto de fondo_devuelto).
        assertThat(contar(
                        """
                        SELECT jsonb_array_length(payload -> 'devoluciones') FROM garantia.evento_dominio
                         WHERE tipo = 'garantia.fondo_devuelto' AND agregado_id = ?
                        """,
                        c.fondo()))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("limite: deuda mayor que su aporte: no recibe nada, se reparte entre cumplidores y la deuda sigue")
    void repartoEntreCumplidores() {
        Caso c = grupo("150.00");
        cerrar(c, "150.00");

        assertThat(devueltos(c)).containsExactly("0.00", "75.00", "75.00");
        assertThat(debe(c)).isEqualByComparingTo("50.00");
        assertThat(saldo(c)).isEqualByComparingTo("0.00");
        imprimirAsientos("cubierto-150", c);
    }

    @Test
    @DisplayName("limite: el centavo que no divide se asigna y no se pierde")
    void residuo() {
        Caso c = grupo("100.01");
        cerrar(c, "199.99");

        assertThat(devueltos(c)).containsExactly("0.00", "99.99", "100.00");
    }

    @Test
    @DisplayName("idempotencia: el mismo aviso dos veces cierra y devuelve una sola vez")
    void repetido() {
        Caso c = grupo("50.00");
        cerrar(c, "250.00");
        int antes = filas(c);

        assertThat(cerrar(c, "0.00").resultado()).isEqualTo(Resultado.YA_CERRADO);
        assertThat(filas(c)).isEqualTo(antes);
    }

    @Test
    @DisplayName("concurrencia: cuatro cierres a la vez devuelven una sola vez")
    void carrera() {
        Caso c = grupo("50.00");
        var fallos = IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> catchThrowable(() -> cerrar(c, "250.00"))))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .filter(Objects::nonNull)
                .toList();

        assertThat(fallos).isEmpty();
        assertThat(devueltos(c)).hasSize(3);
    }

    @Test
    @DisplayName("concurrencia: la devolucion del organizador despues del cierre no encuentra nada que devolver")
    void despuesDelCierre() {
        Caso c = grupo(null);
        cerrar(c, "300.00");
        var gestor = contextoDe(fixtura.usuario());

        catchThrowable(() ->
                transaccion.execute(t -> devolucionCU.devolver(new EntradaDevolucion(c.grupo(), true, 0), gestor)));

        assertThat(devueltos(c)).containsExactly("100.00", "100.00", "100.00");
        assertThat(saldo(c)).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("concurrencia: si la devolucion llego primero, el cierre no vuelve a devolver")
    void antesDelCierre() {
        Caso c = grupo(null);
        var gestor = contextoDe(fixtura.usuario());
        transaccion.execute(t -> devolucionCU.devolver(new EntradaDevolucion(c.grupo(), true, 0), gestor));
        int antes = filas(c);

        assertThat(cerrar(c, "0.00").resultado()).isEqualTo(Resultado.YA_CERRADO);
        assertThat(filas(c)).isEqualTo(antes);
    }

    @Test
    @DisplayName("rechaza: si el mayor no responde o no cuadra, no se escribe nada")
    void sinMayorNoCierra() {
        Caso c = grupo("50.00");
        int antes = filas(c);

        assertThatThrownBy(() -> cierre((g, m) -> Optional.empty()).cerrar(c.grupo(), UUID.randomUUID()))
                .hasMessageContaining("mayor");
        assertThatThrownBy(() -> cerrar(c, "249.99")).hasMessageContaining("no cuadra");

        assertThat(filas(c)).isEqualTo(antes);
        assertThat(estado(c)).isEqualTo("ACTIVO");
        assertThat(debe(c)).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("rechaza: el cierre de un grupo no toca el fondo de otro, y un grupo sin fondo no hace nada")
    void cadaGrupoLoSuyo() {
        Caso a = grupo("150.00");
        Caso b = grupo(null);
        cerrar(a, "150.00");

        assertThat(saldo(b)).isEqualByComparingTo("300.00");
        assertThat(estado(b)).isEqualTo("ACTIVO");
        assertThat(cierre(mayorDice("0.00"))
                        .cerrar(UUID.randomUUID(), UUID.randomUUID())
                        .resultado())
                .isEqualTo(Resultado.SIN_FONDO);
    }

    @Test
    @DisplayName("el aviso de ciclo cerrado cierra una sola vez; sin correlacion o ilegible no se toca nada")
    void porElAviso() {
        Caso c = grupo("50.00");
        var oyente = new ConsumidorDeCicloDelGrupoKafka(null, conReintento("250.00"), Reloj.delSistema());
        var aviso = new ConsumerRecord<>(
                "aportaya.grupos.ciclo_cerrado", 0, 0L, "k", "{\"grupoId\":\"%s\"}".formatted(c.grupo()));

        assertThatThrownBy(() -> oyente.alTerminar(aviso)).hasMessageContaining("correlation_id");
        assertThat(estado(c)).isEqualTo("ACTIVO");

        aviso.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        oyente.alTerminar(aviso);
        oyente.alTerminar(aviso);

        assertThat(devueltos(c)).hasSize(3);
    }

    @Test
    @DisplayName("el cierre frenado se anota una vez, se reintenta y cierra cuando el libro cuadra")
    void frenadoYReintentado() {
        Caso c = grupo("50.00");

        assertThat(conReintento("1.00").intentar(c.grupo(), UUID.randomUUID())).isFalse();
        assertThat(conReintento("1.00").reintentarLosFrenados()).isZero();
        assertThat(estado(c)).isEqualTo("ACTIVO");
        String anotados = "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.cierre_frenado'";
        assertThat(contar(anotados + " AND agregado_id = ?", c.grupo())).isEqualTo(1);

        assertThat(conReintento("250.00").reintentarLosFrenados()).isEqualTo(1);
        assertThat(estado(c)).isEqualTo("CERRADO");
    }
}
