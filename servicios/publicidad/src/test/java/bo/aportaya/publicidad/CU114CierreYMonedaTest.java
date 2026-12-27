package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.infraestructura.FacturacionRepositorio;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-114 · lo que haria facturar mal: un mes que sigue abierto, otra moneda o una cuenta por cobrar ajena (R5, #998). */
class CU114CierreYMonedaTest extends EscenarioDeCampana {

    private final YearMonth mes = MES_TERMINADO;

    private CU114LiquidarPublicidad.Salida liquidarA(Instant momento, String periodo, UUID cuentaPorCobrar) {
        var liquidacion = new CU114LiquidarPublicidad(
                new Datos(dsl),
                new FacturacionRepositorio(),
                new AnuncianteRepositorio(),
                new Outbox("publicidad"),
                Reloj.fijo(momento));
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_publicidad");
            return liquidacion.liquidar(
                    new CU114LiquidarPublicidad.Entrada(cuentaId, periodo, null, cuentaPorCobrar), operaciones);
        });
    }

    private Instant inicioDelMesSiguiente() {
        return mes.plusMonths(1).atDay(1).atStartOfDay(Reloj.ZONA).toInstant();
    }

    private void unaVista() {
        transaccion.execute(t -> entregaDelMesCU.entregar(new Entrada(espacioId, null), operaciones));
    }

    private int facturas() {
        return contar(
                "SELECT count(*)::int FROM publicidad.factura_publicidad WHERE cuenta_publicitaria_id = ?", cuentaId);
    }

    @Test
    @DisplayName("rechaza · un mes que no termino no se liquida: lo que se consuma despues no se cobraria nunca")
    void mesAbierto() {
        campanaEnAire("500.00", "50.00", "20.00", "CPM");
        unaVista();
        assertThatThrownBy(() -> liquidarA(inicioDelMesSiguiente().minusSeconds(1), mes.toString(), null))
                .hasMessageContaining("no termino");
        assertThatThrownBy(() -> liquidarA(inicioDelMesSiguiente(), mes.toString(), null))
                .as("a las 00:00 todavia puede entrar una vista empezada a las 23:59")
                .hasMessageContaining("no termino");
        assertThat(facturas()).isZero();

        for (int i = 0; i < 5; i++) {
            unaVista();
        }
        var factura = liquidarA(inicioDelMesSiguiente().plus(Duration.ofHours(1)), mes.toString(), null);
        assertThat(factura.montoTotal()).isEqualByComparingTo("0.12");
    }

    @Test
    @DisplayName("rechaza · un consumo en otra moneda no se factura ni se suma, aunque la campana sea de antes")
    void otraMoneda() {
        var enAire = campanaEnAire("500.00", "50.00", "20.00", "CPM");
        unaVista();
        // Una campana en dolares sobre una cuenta en bolivianos, como las que el alta dejaba pasar.
        dslFixtura.execute(
                "INSERT INTO publicidad.impresion_anuncio (anuncio_id, mostrada_en, costo, moneda) VALUES (?, ?::timestamptz, 3, 'USD')",
                enAire.anuncioId(),
                mes.atDay(3).atStartOfDay(Reloj.ZONA).toOffsetDateTime());

        assertThatThrownBy(() -> liquidarA(inicioDelMesSiguiente().plus(Duration.ofDays(1)), mes.toString(), null))
                .hasMessageContaining("otra moneda");
        assertThat(facturas()).isZero();
        assertThatThrownBy(() -> transaccion.execute(
                        t -> liquidacionCU.consumoDelPeriodo(cuentaId, mes.toString(), operaciones)))
                .hasMessageContaining("otra moneda");
    }

    @Test
    @DisplayName(
            "rechaza · un anuncio en una moneda distinta a la de su cuenta no se elige: no gasta lo que no se puede facturar")
    void entregaEnOtraMoneda() {
        var enAire = campanaEnAire("500.00", "50.00", "20.00", "CPM");
        dslFixtura.execute("UPDATE publicidad.conjunto_anuncios SET moneda = 'USD' WHERE id = ?", enAire.conjuntoId());
        var entrega = transaccion.execute(t -> entregaCU.entregar(new Entrada(espacioId, null), operaciones));
        assertThat(entrega.anuncioId()).isNull();
    }

    @Test
    @DisplayName("rechaza · la cuenta por cobrar la abre erp: no se acepta una ajena ni una inventada")
    void cuentaPorCobrarAjena() {
        campanaEnAire("500.00", "50.00", "20.00", "CPM");
        unaVista();
        Instant cerrado = inicioDelMesSiguiente().plus(Duration.ofDays(1));
        for (UUID ajena : new UUID[] {fixtura.cuentaPorCobrar("1.00"), UUID.randomUUID()}) {
            assertThatThrownBy(() -> liquidarA(cerrado, mes.toString(), ajena)).hasMessageContaining("la abre erp");
        }
        assertThat(facturas()).isZero();
    }

    @Test
    @DisplayName("rechaza · un mes que no existe se dice en palabras, no con un error interno")
    void mesInexistente() {
        for (String periodo : new String[] {"2026-13", "2026-00"}) {
            assertThatThrownBy(() -> liquidarA(Instant.now(), periodo, null)).hasMessageContaining("mes no existe");
        }
    }

    @Test
    @DisplayName("rechaza · R-PUB-40 · a una factura emitida no se le agrega una linea que no cierra con su total")
    void lineaDeMas() {
        var enAire = campanaEnAire("500.00", "50.00", "20.00", "CPM");
        unaVista();
        var factura = liquidarA(inicioDelMesSiguiente().plus(Duration.ofDays(1)), mes.toString(), null);
        var otra = campanaEnAire("500.00", "50.00", "20.00", "CPM");

        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO publicidad.linea_factura_publicidad
                            (factura_publicidad_id, campana_publicitaria_id, consumo, monto, moneda)
                        VALUES (?, ?, 9, 9, 'BOB')
                        """,
                        factura.facturaPublicidadId(),
                        otra.campanaId()))
                .hasStackTraceContaining("R-PUB-40");
        assertThat(enAire.campanaId()).isNotEqualTo(otra.campanaId());
    }

    @Test
    @DisplayName("rechaza · R-PUB-50 · el mes en curso no se factura aunque el reloj del servicio este adelantado")
    void relojAdelantado() {
        var enAire = campanaEnAire("500.00", "50.00", "20.00", "CPM");
        dslFixtura.execute(
                "INSERT INTO publicidad.impresion_anuncio (anuncio_id, mostrada_en, costo, moneda) VALUES (?, now(), 5, 'BOB')",
                enAire.anuncioId());
        String enCurso = YearMonth.now(Reloj.ZONA).toString();
        assertThatThrownBy(() -> liquidarA(Instant.now().plus(Duration.ofDays(40)), enCurso, null))
                .hasMessageContaining("no termino");
        assertThat(facturas()).isZero();
    }
}
