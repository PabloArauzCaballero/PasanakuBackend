package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Perfil;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.CategoriasDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-140 · las estadisticas de la pagina del socio que el veredicto R0 del PR #616 encontro sin proteccion: la vigencia
 * de las publicaciones activas (R0-4), las ventas contadas con el rol REAL del servicio y la RLS de
 * {@code compra_a_aliado} (R0-5) y el plazo medido con la PRIMERA operacion ENTREGA (R0-7, AMB-L1-3). Contra
 * PostgreSQL real; datos SINTETICOS (regla 97.6), sin depender de la semilla 27: las categorias las crea la fixtura.
 */
class CU140PerfilDelSocioTest extends BaseDeLaTienda {

    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    private CU140ExplorarLaTienda tienda;
    private FixturaDeLaTienda tiendaFixtura;
    private UUID almacen;
    private UUID tecnologia;

    @BeforeEach
    void preparar() {
        tienda = new CU140ExplorarLaTienda(
                new Datos(dsl),
                new CatalogoDeAliadosRepositorio(),
                new CategoriasDeLaTiendaRepositorio(),
                new PerfilDeSocioRepositorio(),
                new GuardadosRepositorio(),
                Reloj.fijo(AHORA.toInstant()));
        tiendaFixtura = new FixturaDeLaTienda(dslFixtura, fixtura);
        almacen = tiendaFixtura.categoria("ALMACEN", "Almacén y abarrotes", 10, true);
        tecnologia = tiendaFixtura.categoria("TECNOLOGIA", "Tecnología", 20, true);
    }

    @AfterEach
    void limpiar() {
        tiendaFixtura.limpiar();
    }

    @Test
    @DisplayName("cuadre: publicacionesActivas y la categoría principal cuentan solo lo que está a la venta ahora"
            + " (una vencida, una futura y una con la pieza PENDIENTE no suman)")
    void soloLoVigente() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba vigencia");
        tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Arroz vigente"), almacen, "10.00", 2, AHORA.minusDays(3));
        UUID pieza = tiendaFixtura.pieza(socio, "Radio de prueba");
        // DOS de cada clase que NO esta a la venta, todas en TECNOLOGIA: si una sola condicion de la consulta se
        // pierde (vencida, futura o pieza sin aprobar), esa clase suma 2 y TECNOLOGIA le gana a ALMACEN (1). Con una
        // sola por clase empataban 1 a 1 y el desempate por orden del carrusel elegia ALMACEN igual (R1-616 hallazgo
        // 1).
        for (int i = 0; i < 2; i++) {
            tiendaFixtura.publicacion(socio, pieza, tecnologia, "90.00", 2, AHORA.minusDays(10), AHORA.minusSeconds(1));
            tiendaFixtura.publicacion(socio, pieza, tecnologia, "90.00", 2, AHORA.plusDays(1));
            tiendaFixtura.publicacion(
                    socio,
                    tiendaFixtura.pieza(socio, "Radio sin aprobar " + i, null, "PENDIENTE"),
                    tecnologia,
                    "90.00",
                    2,
                    AHORA.minusDays(1));
        }

        Perfil perfil = perfilDe(socio);
        assertThat(perfil.publicacionesActivas()).isEqualTo(1);
        assertThat(perfil.categoriaPrincipal().orElseThrow().codigo()).isEqualTo("ALMACEN");
    }

    @Test
    @DisplayName("rls: con el rol real del servicio (svc_publicidad) y otra persona mirando, el perfil cuenta las"
            + " ventas de TODOS los compradores, y la consulta solo devuelve números")
    void ventasConElRolReal() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba rls");
        UUID publicacion = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Canasta rls"), almacen, "85.00", 3, AHORA.minusDays(10));
        UUID pagada = tiendaFixtura.compra(publicacion, "PAGADA", AHORA.minusDays(5), Duration.ofDays(2));
        tiendaFixtura.compra(publicacion, "ENTREGA_CONFIRMADA", AHORA.minusDays(4), Duration.ofDays(2));
        tiendaFixtura.resena(pagada, 5, 4, "PUBLICADA");

        // Quien mira NO es el comprador de la fixtura: sin el rol de sistema, la RLS de titular le dejaria ver 0.
        ContextoSesion otraPersona = contextoDe(UUID.randomUUID());
        Perfil perfil = transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_publicidad");
            return tienda.perfil(socio, otraPersona).orElseThrow();
        });
        assertThat(perfil.ventasConfirmadas()).isEqualTo(2);
        assertThat(perfil.entregaPromedioDias()).contains("2.0");
        assertThat(perfil.calificacion().cantidad()).isEqualTo(1);
        assertThat(perfil.publicacionesActivas()).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: el plazo de entrega promedio se mide hasta la PRIMERA operación ENTREGA de cada compra"
            + " (AMB-L1-3), aunque la compra tenga dos")
    void primeraEntrega() {
        UUID socio = tiendaFixtura.socio("ACTIVO", "Aliado de prueba plazo");
        UUID publicacion = tiendaFixtura.publicacion(
                socio, tiendaFixtura.pieza(socio, "Balde de prueba"), almacen, "20.00", 3, AHORA.minusDays(10));
        OffsetDateTime creada = AHORA.minusDays(6);
        UUID compra = tiendaFixtura.compra(publicacion, "PAGADA", creada, Duration.ofDays(3));
        // El esquema no impide una segunda ENTREGA (solo la clave es unica): la primera, a 1 dia, es la que vale.
        dslFixtura.execute(
                """
                INSERT INTO publicidad.compra_a_aliado_operacion (compra_a_aliado_id, tipo, clave_idempotencia, creada_en)
                VALUES (?, 'ENTREGA', ?, ?::timestamptz)
                """,
                compra,
                "entrega-primera-" + compra,
                creada.plusDays(1));

        Perfil perfil = perfilDe(socio);
        assertThat(perfil.ventasConfirmadas()).isEqualTo(1);
        assertThat(perfil.entregaPromedioDias()).contains("1.0");
    }

    private Perfil perfilDe(UUID socio) {
        return transaccion
                .execute(e -> tienda.perfil(socio, contextoDe(UUID.randomUUID())))
                .orElseThrow();
    }
}
