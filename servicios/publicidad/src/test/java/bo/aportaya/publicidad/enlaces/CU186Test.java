package bo.aportaya.publicidad.enlaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.publicidad.enlaces.aplicacion.CU186AdministrarPaginas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarPaginas;
import bo.aportaya.publicidad.enlaces.dominio.Bloque;
import bo.aportaya.publicidad.enlaces.dominio.PaginaDeEnlaces;
import bo.aportaya.publicidad.enlaces.dominio.VersionDePagina;
import bo.aportaya.publicidad.enlaces.infraestructura.PaginaRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.VersionDePaginaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/** CU-186 contra PostgreSQL real y con el rol del servicio. Datos sinteticos. */
class CU186Test extends BaseDeEnlaces {

    static CU186AdministrarPaginas cu186;
    static ConsultarPaginas paginas;

    @BeforeAll
    static void armarPaginas() {
        var fuente = ComoElServicio.conRol("svc_publicidad");
        var base = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        var tx = new TransaccionDeSocios(new Datos(base), new DataSourceTransactionManager(fuente));
        var versiones = new VersionDePaginaRepositorio();
        var repositorio = new PaginaRepositorio(versiones);
        var config = new ConfiguracionDeEnlaces("https://ir.aportaya.example", List.of("aportaya.example"));
        cu186 = new CU186AdministrarPaginas(tx, repositorio, versiones, config, AHORA::get);
        paginas = new ConsultarPaginas(tx, repositorio, versiones);
    }

    private static Bloque titulo(String texto) {
        return new Bloque(Bloque.TITULO, texto, null);
    }

    private static Bloque enlace(String destino) {
        return new Bloque(Bloque.ENLACE, "Entrá acá", destino);
    }

    private PaginaDeEnlaces conBorrador(Bloque... bloques) {
        PaginaDeEnlaces nueva = cu186.crear("Feria de prueba", operador);
        return cu186.guardar(nueva.id(), nueva.nombre(), List.of(bloques), nueva.version(), operador);
    }

    private static Traza traza() {
        return new Traza(UUID.randomUUID().toString());
    }

    private static List<Bloque> visible(PaginaDeEnlaces p) {
        return paginas.publicados(p.codigo(), traza()).orElse(List.of());
    }

    private UUID idDe(PaginaDeEnlaces pagina, int lugar) {
        return visible(pagina).get(lugar).identificador();
    }

    @Test
    void cu186_con_destinos_permitidos_publica_sola_y_el_borrador_no_se_ve() {
        PaginaDeEnlaces p = conBorrador(titulo("Hola"), enlace(PERMITIDO));
        assertThat(paginas.publicados(p.codigo(), traza())).as("sin publicar").isEmpty();

        PaginaDeEnlaces publicada = cu186.publicar(p.id(), p.version(), operador);
        assertThat(publicada.publicada().orElseThrow().via()).isEqualTo(VersionDePagina.LISTA_PERMITIDA);
        assertThat(visible(p)).extracting(Bloque::texto).containsExactly("Hola", "Entrá acá");
        assertThat(paginas.destinoDeBloque(p.codigo(), idDe(p, 1), traza())
                        .map(ConsultarPaginas.BloqueAbierto::destino))
                .contains(PERMITIDO);
        assertThat(paginas.destinoDeBloque(p.codigo(), idDe(p, 0), traza()))
                .as("un titulo")
                .isEmpty();
        assertThat(paginas.destinoDeBloque(p.codigo(), UUID.randomUUID(), traza()))
                .isEmpty();
        UUID viejo = idDe(p, 1);

        cu186.guardar(p.id(), p.nombre(), List.of(titulo("Otro")), publicada.version(), operador);
        assertThat(visible(p)).extracting(Bloque::texto).containsExactly("Hola", "Entrá acá");

        // Otro destino en el mismo lugar: el identificador de antes no lo abre.
        PaginaDeEnlaces otra = cu186.guardar(
                p.id(), p.nombre(), List.of(enlace(PERMITIDO + "?n=2")), publicada.version() + 1, operador);
        cu186.publicar(p.id(), otra.version(), operador);
        assertThat(paginas.destinoDeBloque(p.codigo(), viejo, traza())).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un destino fuera de la lista permitida · Cuando se publica la página · Entonces sigue visible lo anterior hasta que otra persona la aprueba")
    void cu186_un_destino_ajeno_espera_a_otra_persona_y_mientras_se_ve_lo_anterior() {
        PaginaDeEnlaces p = conBorrador(titulo("Antes"));
        p = cu186.publicar(p.id(), p.version(), operador);
        p = cu186.guardar(p.id(), p.nombre(), List.of(enlace(AJENO)), p.version(), operador);
        PaginaDeEnlaces pedida = cu186.publicar(p.id(), p.version(), operador);
        UUID version = pedida.pendiente().orElseThrow().id();

        assertThat(visible(pedida)).extracting(Bloque::texto).containsExactly("Antes");
        rechaza("AP-CU186-03", () -> cu186.decidir(pedida.id(), version, true, null, operador));
        rechaza("AP-CU186-05", () -> cu186.decidir(pedida.id(), version, false, " ", aprobador));

        PaginaDeEnlaces aprobada = cu186.decidir(pedida.id(), version, true, null, aprobador);
        assertThat(aprobada.pendiente()).isEmpty();
        assertThat(paginas.destinoDeBloque(aprobada.codigo(), idDe(aprobada, 0), traza())
                        .map(ConsultarPaginas.BloqueAbierto::destino))
                .contains(AJENO);
        rechaza("AP-CU186-04", () -> cu186.decidir(pedida.id(), version, false, "tarde", aprobador));
    }

    @Test
    void cu186_rechazar_deja_lo_publicado_y_pedir_de_nuevo_reemplaza_la_pendiente() {
        PaginaDeEnlaces p = conBorrador(enlace(AJENO));
        PaginaDeEnlaces primera = cu186.publicar(p.id(), p.version(), operador);
        PaginaDeEnlaces editada =
                cu186.guardar(p.id(), p.nombre(), List.of(enlace(AJENO + "/dos")), primera.version(), operador);
        PaginaDeEnlaces segunda = cu186.publicar(p.id(), editada.version(), operador);
        UUID vieja = primera.pendiente().orElseThrow().id();
        rechaza("AP-CU186-04", () -> cu186.decidir(p.id(), vieja, true, null, aprobador));

        UUID nueva = segunda.pendiente().orElseThrow().id();
        PaginaDeEnlaces rechazada = cu186.decidir(p.id(), nueva, false, "no es nuestro", aprobador);
        assertThat(rechazada.pendiente()).isEmpty();
        assertThat(paginas.publicados(p.codigo(), traza())).isEmpty();
    }

    @Test
    void cu186_restaurar_crea_una_version_nueva_con_la_misma_regla() {
        PaginaDeEnlaces p = conBorrador(titulo("Uno"));
        p = cu186.publicar(p.id(), p.version(), operador);
        UUID uno = p.publicada().orElseThrow().id();
        p = cu186.guardar(p.id(), p.nombre(), List.of(titulo("Dos")), p.version(), operador);
        p = cu186.publicar(p.id(), p.version(), operador);

        PaginaDeEnlaces vuelta = cu186.restaurar(p.id(), uno, p.version(), operador);
        assertThat(visible(vuelta)).extracting(Bloque::texto).containsExactly("Uno");
        assertThat(vuelta.borrador()).extracting(Bloque::texto).containsExactly("Uno");
        var historia = paginas.versiones(p.id(), null, null, operador).items();
        assertThat(historia).extracting(VersionDePagina::numero).containsExactly(3, 2, 1);
        assertThat(historia.getFirst().restauradaDe()).isEqualTo(1);
        assertThat(historia)
                .extracting(VersionDePagina::estado)
                .containsExactly("PUBLICADA", "REEMPLAZADA", "REEMPLAZADA");
    }

    @Test
    @DisplayName(
            "Dada una versión publicada · Cuando alguien intenta editarla en la base · Entonces la base lo rechaza")
    void cu186_la_base_no_deja_editar_ni_borrar_una_version_publicada() {
        PaginaDeEnlaces p = conBorrador(titulo("Fija"));
        UUID version = cu186.publicar(p.id(), p.version(), operador)
                .publicada()
                .orElseThrow()
                .id();

        assertThatThrownBy(() -> dsl.execute(
                        "update publicidad.version_pagina_enlaces set contenido = '[]' where id = ?", version))
                .hasMessageContaining("R-ENL-05");
        assertThatThrownBy(() -> dsl.execute("delete from publicidad.version_pagina_enlaces where id = ?", version))
                .hasMessageContaining("version_pagina_enlaces");
        assertThat(visible(p)).extracting(Bloque::texto).containsExactly("Fija");
    }

    @Test
    void cu186_no_publica_vacio_ni_lo_mismo_ni_con_una_version_vieja() {
        PaginaDeEnlaces vacia = cu186.crear("Vacía", operador);
        rechaza("AP-CU186-06", () -> cu186.publicar(vacia.id(), vacia.version(), operador));

        PaginaDeEnlaces p = conBorrador(titulo("Igual"));
        PaginaDeEnlaces publicada = cu186.publicar(p.id(), p.version(), operador);
        rechaza("AP-CU186-06", () -> cu186.publicar(p.id(), publicada.version(), operador));
        rechaza("AP-CU186-02", () -> cu186.publicar(p.id(), p.version(), operador));
        rechaza("AP-CU186-09", () -> paginas.una(UUID.randomUUID(), operador));
    }

    @Test
    @DisplayName("Dado un título con marcas de HTML · Cuando se ve la página · Entonces se lee como texto")
    void cu186_los_bloques_se_validan_y_un_script_en_un_titulo_queda_como_texto() {
        PaginaDeEnlaces p = cu186.crear("Bloques", operador);
        for (Bloque malo : List.of(
                titulo(" "),
                titulo("x".repeat(81)),
                new Bloque(Bloque.TEXTO, "hola", PERMITIDO),
                enlace("http://aportaya.example"),
                enlace("javascript:alert(1)"),
                enlace(null))) {
            rechaza("AP-CU186-01", () -> cu186.guardar(p.id(), "x", List.of(malo), p.version(), operador));
        }
        var muchos = new ArrayList<Bloque>();
        for (int i = 0; i <= Bloque.BLOQUES_POR_PAGINA; i++) {
            muchos.add(titulo("n" + i));
        }
        rechaza("AP-CU186-01", () -> cu186.guardar(p.id(), "x", muchos, p.version(), operador));

        String script = "<script>alert(1)</script>";
        PaginaDeEnlaces guardada = cu186.guardar(p.id(), "x", List.of(titulo(script)), p.version(), operador);
        assertThat(guardada.borrador()).extracting(Bloque::texto).containsExactly(script);
    }

    @Test
    void cu186_dos_publicaciones_a_la_vez_dejan_una_sola_version() {
        PaginaDeEnlaces p = conBorrador(titulo("Carrera"));
        ContextoSesion otra = persona();
        var a = CompletableFuture.supplyAsync(() -> intento(p, operador));
        var b = CompletableFuture.supplyAsync(() -> intento(p, otra));

        assertThat(List.of(a.join(), b.join())).containsExactlyInAnyOrder(true, false);
        assertThat(paginas.versiones(p.id(), null, null, operador).items()).hasSize(1);
    }

    @Test
    void cu186_el_listado_marca_las_que_esperan_aprobacion() {
        PaginaDeEnlaces p = conBorrador(enlace(AJENO));
        cu186.publicar(p.id(), p.version(), operador);

        var porAprobar = paginas.listar(true, 100, null, null, operador).items();
        assertThat(porAprobar)
                .filteredOn(f -> f.pagina().id().equals(p.id()))
                .singleElement()
                .satisfies(f -> assertThat(f.porAprobar()).isTrue());
    }

    private static boolean intento(PaginaDeEnlaces p, ContextoSesion quien) {
        try {
            cu186.publicar(p.id(), p.version(), quien);
            return true;
        } catch (bo.aportaya.plataforma.dominio.ErrorDeNegocio perdio) {
            return false;
        }
    }

    @Test
    @DisplayName("rechaza · R-ENL-06 el código no cambia, y R-ENL-07 quien propone no aprueba")
    void cu186_la_base_cuida_el_codigo_y_los_cuatro_ojos() {
        PaginaDeEnlaces p = conBorrador(enlace(AJENO));
        cu186.publicar(p.id(), p.version(), operador);

        assertThatThrownBy(() ->
                        dsl.execute("update publicidad.pagina_enlaces set codigo = 'OtroCodigo1' where id = ?", p.id()))
                .hasMessageContaining("R-ENL-06");
        assertThatThrownBy(() -> dsl.execute(
                        """
                        update publicidad.version_pagina_enlaces
                        set estado = 'PUBLICADA', resuelta_por = propuesta_por, resuelta_en = now()
                        where pagina_enlaces_id = ? and estado = 'PENDIENTE'""",
                        p.id()))
                .hasMessageContaining("ck_version_pagina_enlaces_cuatro_ojos");
    }
}
