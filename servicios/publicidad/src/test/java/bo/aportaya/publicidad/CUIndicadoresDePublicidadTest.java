package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import bo.aportaya.publicidad.aplicacion.IndicadoresDeAnuncios;
import bo.aportaya.publicidad.aplicacion.IndicadoresDeComercios;
import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import bo.aportaya.publicidad.enlaces.infraestructura.AperturaRepositorio;
import bo.aportaya.publicidad.infraestructura.IndicadoresDePublicidadRepositorio;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · Comercial y Marketing de {@code publicidad}, cada uno contra la consulta directa y con el rol del servicio. */
class CUIndicadoresDePublicidadTest extends EscenarioDeCampana {

    private final IndicadoresDePublicidadRepositorio repositorio = new IndicadoresDePublicidadRepositorio();
    private FixturaDeLaTienda tienda;

    @AfterEach
    void limpiar() {
        if (tienda != null) {
            tienda.limpiar();
        }
    }

    private List<Calculado> calcular(CalculadorDeIndicadores calculador, LocalDate dia) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema, d -> calculador.calcular(d, PeriodoDeTablero.dia(dia))));
    }

    private static Calculado de(List<Calculado> c, String codigo) {
        return c.stream()
                .filter(k ->
                        k.indicador().codigo().equals(codigo) && k.indicador().moneda() != Moneda.USD)
                .findFirst()
                .orElseThrow();
    }

    private UUID compra(UUID publicacion, String estado, LocalDate entregada) {
        OffsetDateTime cuando = entregada.atTime(12, 0).atZone(Reloj.ZONA).toOffsetDateTime();
        UUID id = tienda.compra(publicacion, estado, cuando.minusDays(2), Duration.ofDays(2));
        dslFixtura.execute(
                "UPDATE publicidad.compra_a_aliado SET entregada_en = ?::timestamptz WHERE id = ?", cuando, id);
        return id;
    }

    @Test
    @DisplayName("cuadre: compras entregadas y comercios con venta; ni la liberada ni la de pago deshecho cuentan")
    void comercios() {
        tienda = new FixturaDeLaTienda(dslFixtura, fixtura);
        LocalDate dia = LocalDate.of(2003, 4, 9);
        UUID a = tienda.socio("ACTIVO", "Aliado tablero A");
        UUID b = tienda.socio("ACTIVO", "Aliado tablero B");
        OffsetDateTime desde = dia.minusDays(30).atStartOfDay(Reloj.ZONA).toOffsetDateTime();
        UUID deA = tienda.publicacion(a, tienda.pieza(a, "Pieza A"), null, "10.00", 2, desde);
        UUID deB = tienda.publicacion(b, tienda.pieza(b, "Pieza B"), null, "10.00", 2, desde);
        compra(deA, "PAGADA", dia);
        compra(deA, "ENTREGA_CONFIRMADA", dia);
        compra(deB, "PAGADA", dia);
        compra(deB, "LIBERADA", dia);
        UUID deshecha = compra(deB, "PAGADA", dia);
        dslFixtura.execute("UPDATE publicidad.compra_a_aliado SET pago_revertido_en = now() WHERE id = ?", deshecha);

        var c = calcular(new IndicadoresDeComercios(repositorio), dia);

        var directo = dslFixtura.fetchOne(
                """
                SELECT count(*), count(DISTINCT socio_comercial_id) FROM publicidad.compra_a_aliado
                 WHERE estado IN ('ENTREGA_CONFIRMADA', 'PAGADA') AND pago_revertido_en IS NULL
                   AND (entregada_en AT TIME ZONE 'America/La_Paz')::date = ?
                """,
                dia);
        assertThat(de(c, "COMPRAS_EN_LA_TIENDA").indicador().valor())
                .isEqualByComparingTo("3")
                .isEqualByComparingTo(BigDecimal.valueOf(directo.get(0, Long.class)));
        assertThat(de(c, "COMERCIOS_ACTIVOS").indicador().valor())
                .isEqualByComparingTo("2")
                .isEqualByComparingTo(BigDecimal.valueOf(directo.get(1, Long.class)));
    }

    @Test
    @DisplayName("cuadre: vistas, toques, tasa y presupuesto usado de un día, contra la consulta directa")
    void anuncios() {
        campanaEnAire("500.00", "50.00", "3.00", "CPC");
        LocalDate dia = MES_TERMINADO.atDay(7);
        var entrega = entregaCon(Reloj.fijo(dia.atTime(12, 0).atZone(Reloj.ZONA).toInstant()));
        UUID quienToca = fixtura.usuario();
        var primera = transaccion.execute(t -> entrega.entregar(new Entrada(espacioId, quienToca), operaciones));
        transaccion.execute(t -> entrega.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));
        transaccion.execute(t -> entrega.registrarClic(primera.impresionId(), contextoDe(quienToca)));
        // Nada registra conversiones todavia: la fila se siembra para probar la cuenta.
        dslFixtura.execute(
                """
                INSERT INTO publicidad.conversion_anuncio (impresion_id, tipo, ocurrida_en)
                VALUES (?, 'REGISTRO', ?::timestamptz)
                """,
                primera.impresionId(),
                dia + " 13:00:00-04");

        var c = calcular(new IndicadoresDeAnuncios(repositorio), dia);

        long vistas = contar(
                "SELECT count(*)::int FROM publicidad.impresion_anuncio WHERE (mostrada_en AT TIME ZONE 'America/La_Paz')::date = ?",
                dia);
        long toques = contar(
                "SELECT count(*)::int FROM publicidad.clic_anuncio WHERE (clic_en AT TIME ZONE 'America/La_Paz')::date = ?",
                dia);
        BigDecimal gasto = (BigDecimal) dslFixtura
                .fetchOne(
                        """
                        SELECT round((SELECT COALESCE(SUM(costo), 0) FROM publicidad.impresion_anuncio
                                       WHERE moneda = 'BOB' AND (mostrada_en AT TIME ZONE 'America/La_Paz')::date = ?)
                                   + (SELECT COALESCE(SUM(costo), 0) FROM publicidad.clic_anuncio
                                       WHERE moneda = 'BOB' AND (clic_en AT TIME ZONE 'America/La_Paz')::date = ?), 2)
                        """,
                        dia,
                        dia)
                .get(0);
        assertThat(vistas).isEqualTo(2);
        assertThat(de(c, "ANUNCIOS_MOSTRADOS").indicador().valor()).isEqualByComparingTo(BigDecimal.valueOf(vistas));
        assertThat(de(c, "CLICS_EN_ANUNCIOS").indicador().valor()).isEqualByComparingTo(BigDecimal.valueOf(toques));
        assertThat(de(c, "TASA_DE_CLICS").indicador().valor()).isEqualByComparingTo("50.00");
        assertThat(de(c, "TASA_DE_CLICS").personas().total()).isEqualTo(1);
        assertThat(de(c, "PRESUPUESTO_CONSUMIDO").indicador().valor())
                .isEqualByComparingTo(gasto)
                .isEqualByComparingTo("3.00");
        assertThat(de(c, "CONVERSIONES").indicador().valor())
                .isEqualByComparingTo("1")
                .isEqualByComparingTo(BigDecimal.valueOf(contar(
                        "SELECT count(*)::int FROM publicidad.conversion_anuncio WHERE (ocurrida_en AT TIME ZONE 'America/La_Paz')::date = ?",
                        dia)));
    }

    @Test
    @DisplayName("clics en enlaces: suma los clics del día, sin robots, escaneos ni vistas, ni otros días")
    void clicsEnEnlaces() {
        LocalDate dia = LocalDate.of(1991, 3, 5);
        var aperturas = new AperturaRepositorio();
        UUID enlace = UUID.randomUUID();
        transaccion.executeWithoutResult(t -> {
            aperturas.sumar(dslFixtura, new Apertura(Apertura.ENLACE, enlace, Apertura.CLIC, false), dia);
            aperturas.sumar(dslFixtura, new Apertura(Apertura.ENLACE, enlace, Apertura.CLIC, false), dia);
            aperturas.sumar(dslFixtura, new Apertura(Apertura.ENLACE, enlace, Apertura.CLIC, true), dia);
            aperturas.sumar(dslFixtura, new Apertura(Apertura.ENLACE, enlace, Apertura.ESCANEO, false), dia);
            aperturas.sumar(dslFixtura, new Apertura(Apertura.PAGINA, enlace, Apertura.VISTA, false), dia);
            aperturas.sumar(dslFixtura, new Apertura(Apertura.ENLACE, enlace, Apertura.CLIC, false), dia.plusDays(1));
        });

        var c = calcular(new IndicadoresDeAnuncios(repositorio), dia);

        assertThat(de(c, "CLICS_EN_ENLACES").indicador().valor()).isEqualByComparingTo("2");
    }

    @Test
    @DisplayName("límite: un día sin nada no publica ceros ni una tasa")
    void vacio() {
        var c = calcular(new IndicadoresDeAnuncios(repositorio), LocalDate.of(1990, 1, 1));

        assertThat(c).allSatisfy(k -> assertThat(k.indicador().valor()).isNull());
    }
}
