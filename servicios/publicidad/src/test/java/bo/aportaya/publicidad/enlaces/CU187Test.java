package bo.aportaya.publicidad.enlaces;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeTiendas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarAperturas;
import bo.aportaya.publicidad.enlaces.aplicacion.ContadorDeAperturas;
import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import bo.aportaya.publicidad.enlaces.dominio.Enlace;
import bo.aportaya.publicidad.enlaces.infraestructura.AperturaRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.EnlaceRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.PaginaRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.VersionDePaginaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/** CU-187 contra PostgreSQL real: contar sin seguir a nadie. El contador corre en el mismo hilo de la prueba. */
class CU187Test extends BaseDeEnlaces {

    static ContadorDeAperturas contador;
    static ConsultarAperturas estadisticas;

    @BeforeAll
    static void armarContador() {
        var fuente = ComoElServicio.conRol("svc_publicidad");
        var base = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        var tx = new TransaccionDeSocios(new Datos(base), new DataSourceTransactionManager(fuente));
        var aperturas = new AperturaRepositorio();
        contador = new ContadorDeAperturas(tx, aperturas, AHORA::get, Runnable::run);
        estadisticas = new ConsultarAperturas(
                tx,
                aperturas,
                new EnlaceRepositorio(),
                new PaginaRepositorio(new VersionDePaginaRepositorio()),
                AHORA::get);
    }

    private static void abrir(Enlace enlace, String tipo, boolean robot) {
        contador.contar(
                new Apertura(Apertura.ENLACE, enlace.id(), tipo, robot),
                new Traza(UUID.randomUUID().toString()));
    }

    private ConsultarAperturas.Rango rango(Enlace enlace) {
        return estadisticas.deEnlace(enlace.id(), null, null, operador);
    }

    @Test
    void cu187_separa_clics_escaneos_y_robots_y_trae_los_dias_en_cero() {
        Enlace enlace = crear(PERMITIDO);
        abrir(enlace, Apertura.CLIC, false);
        abrir(enlace, Apertura.CLIC, false);
        abrir(enlace, Apertura.ESCANEO, false);
        abrir(enlace, Apertura.CLIC, true);

        var r = rango(enlace);
        assertThat(r.dias()).hasSize(30);
        var hoy = r.dias().getLast();
        assertThat(hoy.clics()).isEqualTo(2);
        assertThat(hoy.escaneos()).isEqualTo(1);
        assertThat(hoy.robots()).isEqualTo(1);
        assertThat(r.dias().getFirst().clics()).isZero();
    }

    @Test
    void cu187_una_pagina_que_no_existe_no_tiene_cuentas() {
        rechaza("AP-CU186-09", () -> estadisticas.dePagina(UUID.randomUUID(), null, null, operador));
    }

    @Test
    void cu187_el_dia_es_el_de_Bolivia() {
        Enlace enlace = crear(PERMITIDO);
        // 02:00 UTC del 2 de marzo son las 22:00 del 1 en La Paz.
        AHORA.set(Instant.parse("2027-03-02T02:00:00Z"));
        abrir(enlace, Apertura.CLIC, false);

        var r = rango(enlace);
        assertThat(r.hasta()).isEqualTo(LocalDate.parse("2027-03-01"));
        assertThat(r.dias().getLast().clics()).isEqualTo(1);
    }

    @Test
    void cu187_cincuenta_a_la_vez_suman_cincuenta_en_una_sola_fila() {
        Enlace enlace = crear(PERMITIDO);
        CompletableFuture.allOf(IntStream.range(0, 50)
                        .mapToObj(i -> CompletableFuture.runAsync(() -> abrir(enlace, Apertura.CLIC, false)))
                        .toArray(CompletableFuture[]::new))
                .join();

        assertThat(rango(enlace).dias().getLast().clics()).isEqualTo(50);
        assertThat(dsl.fetchCount(
                        DSL.table("publicidad.apertura_diaria"),
                        DSL.field("recurso_id", UUID.class).eq(enlace.id())))
                .isEqualTo(1);
    }

    @Test
    void cu187_un_rango_al_reves_o_de_mas_de_un_anio_no_se_admite() {
        Enlace enlace = crear(PERMITIDO);
        LocalDate hoy = LocalDate.parse("2027-01-10");
        rechaza("AP-CU187-01", () -> estadisticas.deEnlace(enlace.id(), hoy, hoy.minusDays(1), operador));
        rechaza("AP-CU187-01", () -> estadisticas.deEnlace(enlace.id(), hoy.minusDays(366), hoy, operador));
        rechaza("AP-CU185-09", () -> estadisticas.deEnlace(UUID.randomUUID(), null, null, operador));
    }

    @Test
    void cu187_la_tabla_no_tiene_donde_guardar_quien_abrio() {
        List<String> columnas = dsl.fetch("select column_name from information_schema.columns "
                        + "where table_schema = 'publicidad' and table_name = 'apertura_diaria'")
                .getValues(0, String.class);
        assertThat(columnas)
                .containsExactlyInAnyOrder("id", "recurso_tipo", "recurso_id", "dia", "tipo", "robot", "total");
    }

    @Test
    void cu187_un_robot_se_reconoce_y_la_app_no_lo_es() {
        assertThat(Apertura.pareceRobot("GET", "WhatsApp/2.23")).isTrue();
        assertThat(Apertura.pareceRobot("GET", "facebookexternalhit/1.1")).isTrue();
        assertThat(Apertura.pareceRobot("HEAD", "Mozilla/5.0")).isTrue();
        assertThat(Apertura.pareceRobot("GET", null)).isTrue();
        assertThat(Apertura.pareceRobot("GET", "Dart/3.9 (dart:io)")).isFalse();
        assertThat(Apertura.pareceRobot("GET", "Mozilla/5.0 (Linux; Android 14) Mobile"))
                .isFalse();
    }

    @Test
    void cu188_a_la_tienda_solo_desde_un_telefono_y_si_hay_ficha() {
        var tiendas = new ConfiguracionDeTiendas("https://play.example/app", "");
        String android = "Mozilla/5.0 (Linux; Android 14)";
        assertThat(tiendas.destino(PERMITIDO, Enlace.TIENDA, android)).isEqualTo("https://play.example/app");
        assertThat(tiendas.destino(PERMITIDO, Enlace.WEB, android)).isEqualTo(PERMITIDO);
        assertThat(tiendas.destino(PERMITIDO, Enlace.TIENDA, "Mozilla/5.0 (iPhone)"))
                .isEqualTo(PERMITIDO);
        assertThat(tiendas.destino(PERMITIDO, Enlace.TIENDA, "Dart/3.9 (dart:io)"))
                .isEqualTo(PERMITIDO);
        assertThat(tiendas.destino(PERMITIDO, Enlace.TIENDA, null)).isEqualTo(PERMITIDO);
    }

    @Test
    void cu188_sin_app_se_guarda_y_se_cambia() {
        Enlace enlace = cu185.crear("Con tienda", PERMITIDO, null, null, Enlace.TIENDA, operador);
        assertThat(enlace.sinApp()).isEqualTo(Enlace.TIENDA);
        Enlace igual = cu185.editar(enlace.id(), "Con tienda", null, enlace.version(), operador);
        assertThat(igual.sinApp()).isEqualTo(Enlace.TIENDA);
        Enlace web = cu185.editar(enlace.id(), "Con tienda", null, Enlace.WEB, igual.version(), operador);
        assertThat(web.sinApp()).isEqualTo(Enlace.WEB);
    }
}
