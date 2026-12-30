package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.ConsultarCribadosDePersonas;
import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPersonas;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.Situacion;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDelCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosDePersonasRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.PersonasPorCribarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-06 · la bandeja y el detalle con los que Cumplimiento resuelve, con el rol del servicio. Datos SINTETICOS. */
class BandejaDeCribadosRepositorioTest extends BaseDeCribados {

    private static final String LISTA = "Persona Sintetica Listada|1234567 LP|1980-05-05";

    private DoblesDelCribado fuentes;
    private FuenteDeListasDoble listas;

    @BeforeEach
    void fuentesLimpias() {
        fuentes = new DoblesDelCribado();
        listas = new FuenteDeListasDoble(true, "B-" + UUID.randomUUID(), LISTA, "");
    }

    private ConsultarCribadosDePersonas consultas(FuenteDeListasDoble conListas) {
        return consultas(conListas, CriteriosSinteticos.CRIBADO);
    }

    private ConsultarCribadosDePersonas consultas(FuenteDeListasDoble conListas, CriteriosDelCribado criterios) {
        return new ConsultarCribadosDePersonas(
                new Datos(dslServicio),
                transaccion,
                new CribadosDePersonasRepositorio(),
                bitacora,
                conListas,
                fuentes,
                fuentes,
                Reloj.delSistema(),
                criterios);
    }

    private UUID coincide(String documento, LocalDate nacimiento) {
        UUID persona = usuario();
        fuentes.persona(persona, "Persona Sintética Listada", documento, nacimiento);
        return persona;
    }

    private void cribar() {
        new CribarPersonas(
                        new Datos(dslServicio),
                        transaccion,
                        new CribadosRepositorio(),
                        new PersonasPorCribarRepositorio(),
                        freno,
                        frenos,
                        bitacora,
                        control,
                        listas,
                        fuentes,
                        fuentes,
                        Reloj.delSistema(),
                        "clave-sintetica-de-treinta-y-dos-o-mas",
                        CriteriosSinteticos.CRIBADO,
                        200,
                        50)
                .todas();
    }

    private static UUID cribadoDe(UUID persona) {
        return dslFixtura
                .fetchOne("SELECT id FROM cumplimiento.cribado_contraparte WHERE usuario_id = ?", persona)
                .get(0, UUID.class);
    }

    /** Toda la bandeja, de a dos, como la recorre la pantalla. */
    private List<CribadoDePersona> todos(Situacion situacion, UUID quien) {
        var salida = new ArrayList<CribadoDePersona>();
        Optional<OffsetDateTime> fecha = Optional.empty();
        Optional<UUID> id = Optional.empty();
        while (true) {
            var pagina = consultas(listas).bandeja(situacion, fecha, id, 2, oficial(quien));
            salida.addAll(pagina);
            if (pagina.size() < 2) {
                return salida;
            }
            fecha = Optional.of(pagina.getLast().creadoEn());
            id = Optional.of(pagina.getLast().cribadoId());
        }
    }

    private List<UUID> personas(Situacion situacion, UUID quien) {
        return todos(situacion, quien).stream().map(CribadoDePersona::usuarioId).toList();
    }

    @Test
    @DisplayName("una coincidencia pasa de por resolver a por liberar y a cerrada; la pagina no repite ni saltea")
    void recorrido() {
        UUID una = coincide("1234567 LP", null);
        UUID otra = usuario();
        fuentes.persona(otra, "Alguien Mas", "1234567 LP", null);
        UUID tercera = coincide("9999999 SC", null);
        cribar();
        UUID quien = usuario();
        assertThat(personas(Situacion.POR_RESOLVER, quien))
                .doesNotHaveDuplicates()
                .contains(una, otra, tercera);
        resolverCon(cribadoDe(una), "DESCARTADA", "homonimo: otra fecha de nacimiento", quien);
        resolverCon(cribadoDe(otra), "DESCARTADA", quien);
        assertThat(personas(Situacion.POR_RESOLVER, quien)).contains(tercera).doesNotContain(una, otra);
        assertThat(personas(Situacion.POR_LIBERAR, quien)).contains(una).doesNotContain(otra, tercera);
        assertThat(personas(Situacion.CERRADO, quien)).contains(otra);

        UUID segunda = usuario();
        var paraQuien =
                consultas(listas).detalle(cribadoDe(una), true, oficial(quien)).orElseThrow();
        assertThat(paraQuien.puedeLiberar()).as("la descarto").isFalse();
        var paraOtra = consultas(listas)
                .detalle(cribadoDe(una), true, oficial(segunda))
                .orElseThrow();
        assertThat(paraOtra.puedeLiberar()).isTrue();
        assertThat(paraOtra.puedeResolver()).isFalse();
        assertThat(paraOtra.cribado().fundamento()).contains("homonimo: otra fecha de nacimiento");
        assertThat(consultas(listas)
                        .detalle(cribadoDe(una), false, oficial(segunda))
                        .orElseThrow()
                        .puedeLiberar())
                .as("solo con permiso de ver")
                .isFalse();
        transaccion.execute(t -> liberarSalidas.ejecutar(cribadoDe(una), "homonimo verificado", oficial(segunda)));
        assertThat(personas(Situacion.CERRADO, quien)).contains(una);
    }

    @Test
    @DisplayName("el detalle dice con que coincide y como, sin el documento ni la fecha de la persona, y deja rastro")
    void conQueCoincide() {
        UUID persona = coincide("1234567 SC", LocalDate.parse("1980-05-05"));
        cribar();
        UUID quien = usuario();
        var d = consultas(listas)
                .detalle(cribadoDe(persona), true, oficial(quien))
                .orElseThrow();
        assertThat(d.nombre()).contains("Persona Sintética Listada");
        assertThat(d.puedeResolver()).isTrue();
        assertThat(d.coincidencias().orElseThrow()).singleElement().satisfies(c -> {
            assertThat(c.nombreEnLista()).isEqualTo("persona sintetica listada");
            assertThat(c.documento()).isEqualTo(Comparacion.MISMO_NUMERO);
            assertThat(c.mismaFecha()).contains(true);
        });
        assertThat(bitacora(cribadoDe(persona), "ACCESO_DATOS")).isEqualTo(1);
    }

    @Test
    @DisplayName("con una fuente caida dice que no pudo comparar, no que no coincide")
    void fuenteCaida() {
        UUID persona = coincide("1234567 LP", null);
        cribar();
        fuentes.kycCaido = true;
        var sinKyc = consultas(listas)
                .detalle(cribadoDe(persona), true, oficial(usuario()))
                .orElseThrow();
        assertThat(sinKyc.nombre()).isPresent();
        assertThat(sinKyc.coincidencias()).isEmpty();
        fuentes.identidadCaida = true;
        assertThat(consultas(listas)
                        .detalle(cribadoDe(persona), true, oficial(usuario()))
                        .orElseThrow()
                        .nombre())
                .isEmpty();
        fuentes.kycCaido = false;
        fuentes.identidadCaida = false;
        var sinListas = consultas(new FuenteDeListasDoble(false, "x", LISTA, ""));
        assertThat(sinListas
                        .detalle(cribadoDe(persona), true, oficial(usuario()))
                        .orElseThrow()
                        .coincidencias())
                .isEmpty();
        var sinConfiguracion = consultas(listas, CriteriosSinteticos.SIN_CONFIGURAR)
                .detalle(cribadoDe(persona), true, oficial(usuario()))
                .orElseThrow();
        assertThat(sinConfiguracion.nombre()).isPresent();
        assertThat(sinConfiguracion.coincidencias())
                .as("no disponible, no «ninguna»")
                .isEmpty();
    }

    @Test
    @DisplayName("lo propio no esta en la bandeja ni en el detalle; un cursor a medias se rechaza")
    void loPropio() {
        UUID persona = coincide("1234567 LP", null);
        cribar();
        assertThat(personas(Situacion.POR_RESOLVER, persona)).doesNotContain(persona);
        assertThat(consultas(listas).detalle(cribadoDe(persona), true, oficial(persona)))
                .isEmpty();
        assertThatThrownBy(() -> consultas(listas)
                        .bandeja(
                                Situacion.POR_RESOLVER,
                                Optional.of(OffsetDateTime.now()),
                                Optional.empty(),
                                2,
                                oficial(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU143-22"));
    }
}
