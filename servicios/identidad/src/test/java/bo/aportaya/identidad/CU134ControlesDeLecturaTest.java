package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.AvisoDeAcceso;
import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante.Busqueda;
import bo.aportaya.identidad.aplicacion.ListarUsuariosInternos;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.identidad.infraestructura.RolesYPermisosRepositorio;
import bo.aportaya.identidad.infraestructura.UsuariosInternosRepositorio;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoResumen;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * ADR-095 · lo que se ve y lo que se registra al leer datos de personas, con el rol real ({@code svc_identidad}). Doble
 * declarado (regla 65): el segundo factor, que se prueba aparte.
 */
class CU134ControlesDeLecturaTest extends EscenarioDeCU134 {

    private static final String MOTIVO = "Reclamo telefonico de prueba";

    @Test
    @DisplayName(
            "Dada una busqueda sin resultados · Cuando termina · Entonces deja su rastro, sin el telefono que se busco")
    void laBusquedaVaciaDejaRastro() {
        UUID operador = persona();
        String inexistente = TelefonosDePrueba.unico();

        assertThat(buscar(consultaCon(120, 30), operador, Optional.of(inexistente)))
                .isEmpty();

        assertThat(rastros(operador, "TELEFONO")).isEqualTo(1);
        assertThat(String.valueOf(siembra.fetchValue(
                        "SELECT string_agg(row_to_json(r)::text, ' ') FROM comun.registro_acceso_datos r WHERE usuario_consultor_id = ?",
                        operador)))
                .doesNotContain(inexistente.substring(4));
    }

    @Test
    @DisplayName(
            "Dado el tope por telefono alcanzado · Cuando se busca otro telefono · Entonces se rechaza, y buscar sin telefono sigue andando")
    void topePorTelefono() {
        UUID operador = persona();
        String telefono = telefonoDe(persona());
        var consulta = consultaCon(10, 2);
        buscar(consulta, operador, Optional.of(telefono));
        buscar(consulta, operador, Optional.of(TelefonosDePrueba.unico()));

        assertThatThrownBy(() -> buscar(consulta, operador, Optional.of(telefono)))
                .isInstanceOfSatisfying(LimiteDeUsoExcedido.class, e -> assertThat(e.reintentarEn())
                        .isPositive());
        assertThat(buscar(consulta, operador, Optional.empty())).isNotEmpty();
        assertThat(buscar(consulta, persona(), Optional.of(telefono)))
                .as("el tope es de cada persona")
                .hasSize(1);
    }

    @Test
    @DisplayName(
            "Dada una busqueda frenada por el tope · Cuando se la registra · Entonces queda su rastro, sin el telefono")
    void laFrenadaDejaRastro() {
        UUID operador = persona();
        var pedida = new Busqueda(
                Optional.empty(),
                Optional.of(TelefonosDePrueba.unico()),
                Optional.empty(),
                MOTIVO,
                null,
                Optional.empty(),
                Optional.empty(),
                5);

        comoServicio(() -> {
            consultaCon(1, 1).registrarFrenada(pedida, "10.0.0.1", como(operador));
            return null;
        });

        assertThat(rastros(operador, "TELEFONO")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado que no hay ningun superusuario activo · Cuando se revela un dato · Entonces el hecho ocurre y la alarma lo cuenta")
    void sinSuperusuarioHayAlarma() {
        var metricas = new SimpleMeterRegistry();

        assertThat(revelarSinSuperusuarios(metricas)).isPresent();

        assertThat(metricas.counter("identidad.avisos.sin_superusuario").count())
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado que no hay ningun superusuario activo y la metrica falla · Cuando se revela un dato · Entonces el hecho ocurre igual")
    void laMetricaRotaNoFrenaElHecho() {
        MeterRegistry rota = mock(MeterRegistry.class);
        when(rota.counter(anyString(), any(String[].class))).thenThrow(new IllegalStateException("registro cerrado"));

        assertThat(revelarSinSuperusuarios(rota)).isPresent();

        verify(rota).counter("identidad.avisos.sin_superusuario");
    }

    @Test
    @DisplayName("Dado el tope general alcanzado · Cuando se busca de cualquier forma · Entonces se rechaza")
    void topeGeneral() {
        UUID operador = persona();
        var consulta = consultaCon(1, 1);
        buscar(consulta, operador, Optional.empty());

        assertThatThrownBy(() -> buscar(consulta, operador, Optional.empty())).isInstanceOf(LimiteDeUsoExcedido.class);
    }

    @Test
    @DisplayName(
            "Dado un dato revelado · Cuando se confirma · Entonces se avisa a Sistemas y Seguridad, sin el dato ni la persona")
    void revelarAvisa() {
        UUID superusuario = persona();
        fixtura.asignarRol(superusuario, rolDelCatalogo("SUPER_ADMIN"));
        UUID seguridad = persona();
        fixtura.asignarRol(seguridad, rolDelCatalogo("RESPONSABLE_SEGURIDAD"));
        UUID operador = persona();
        UUID participante = persona();

        comoServicio(() ->
                consultaCon(120, 30).revelar(participante, "TELEFONO", MOTIVO, EVIDENCIA, "10.0.0.1", como(operador)));

        String avisos = String.valueOf(siembra.fetchValue(
                """
                SELECT string_agg(payload::text, ' ') FROM identidad.evento_dominio
                 WHERE tipo = 'identidad.aviso_de_acceso_solicitado' AND agregado_id = ?
                """,
                operador));
        assertThat(avisos)
                .contains("DATO_PERSONAL_VISTO_COMPLETO", superusuario.toString(), seguridad.toString())
                .doesNotContain(participante.toString())
                .doesNotContain(telefonoDe(participante));
    }

    @Test
    @DisplayName(
            "Dado un operador · Cuando otro lo lista, abre su ficha o lo busca por el correo · Entonces el correo y el telefono nunca salen completos y el correo no lo encuentra")
    void elPersonalSaleEnmascarado() {
        String marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        UUID persona = persona();
        siembra.execute(
                "UPDATE identidad.usuario SET correo = ?, nombres = ? WHERE id = ?",
                marca + "@correo.example",
                "Nombre" + marca.substring(0, 6),
                persona);
        siembra.execute(
                "INSERT INTO identidad.usuario_interno (usuario_id, departamento, cargo) VALUES (?, 'SISTEMAS', 'Analista de prueba')",
                persona);
        var accesos = new AccesosRepositorio();
        var repositorio = new UsuariosInternosRepositorio(accesos, new RolesYPermisosRepositorio(accesos));
        var listar = new ListarUsuariosInternos(new Datos(dsl), repositorio, Reloj.delSistema());
        UUID lector = persona();

        List<UsuarioInternoResumen> porNombre = comoServicio(() ->
                listar.listar(null, null, "Nombre" + marca.substring(0, 6), 10, null, null, como(lector), "10.0.0.8"));
        List<UsuarioInternoResumen> porCorreo =
                comoServicio(() -> listar.listar(null, null, marca + "@", 10, null, null, como(lector), "10.0.0.8"));
        var ficha = comoServicio(() ->
                new Datos(dsl).conContexto(como(lector), c -> repositorio.consultar(c, persona, OffsetDateTime.now())));

        assertThat(porCorreo).isEmpty();
        assertThat(porNombre).hasSize(1);
        assertThat(porNombre.get(0).toString() + ficha.orElseThrow())
                .doesNotContain(marca + "@")
                .doesNotContain(telefonoDe(persona));
        assertThat(porNombre.get(0).getCorreo()).contains("•");
        assertThat(ficha.orElseThrow().getTelefono()).contains("•");
    }

    /** Sin nadie a quien avisar, dentro de una transaccion que se deshace: la base la comparten las demas pruebas. */
    private Optional<?> revelarSinSuperusuarios(MeterRegistry metricas) {
        UUID operador = persona();
        UUID participante = persona();
        return transaccion.execute(estado -> {
            estado.setRollbackOnly();
            TransaccionesDePrueba.comoDueno(siembra)
                    .execute(
                            "UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = 'aislamiento de la prueba' WHERE revocada_en IS NULL");
            siembra.execute("SET LOCAL ROLE svc_identidad");
            return consultaCon(120, 30, metricas)
                    .revelar(participante, "TELEFONO", MOTIVO, EVIDENCIA, "10.0.0.1", como(operador));
        });
    }

    private static CU134ConsultarParticipante consultaCon(int porHora, int porTelefono) {
        return consultaCon(porHora, porTelefono, new SimpleMeterRegistry());
    }

    private static CU134ConsultarParticipante consultaCon(int porHora, int porTelefono, MeterRegistry metricas) {
        return new CU134ConsultarParticipante(
                new Datos(dsl),
                new ParticipantesRepositorio(),
                new MedidasDeCuentaRepositorio(),
                (actor, evidencia, acto, recurso) -> EVIDENCIA.equals(evidencia),
                Reloj.delSistema(),
                new AvisoDeAcceso(new Outbox("identidad"), metricas),
                porHora,
                porTelefono);
    }

    private static List<CU134ConsultarParticipante.Resumen> buscar(
            CU134ConsultarParticipante consulta, UUID operador, Optional<String> telefono) {
        return comoServicio(() -> consulta.buscar(
                new Busqueda(
                        Optional.empty(),
                        telefono,
                        Optional.empty(),
                        MOTIVO,
                        null,
                        Optional.empty(),
                        Optional.empty(),
                        5),
                "10.0.0.1",
                como(operador)));
    }

    private static UUID rolDelCatalogo(String codigo) {
        return Optional.ofNullable(siembra.fetchValue("SELECT id FROM identidad.rol WHERE codigo = ?", codigo))
                .map(UUID.class::cast)
                .orElseGet(() -> fixtura.rolGlobal(codigo));
    }

    private static int rastros(UUID operador, String tipo) {
        return siembra.fetchSingle(
                        """
                        SELECT count(*)::int FROM comun.registro_acceso_datos
                         WHERE usuario_consultor_id = ? AND tipo_dato = ? AND operacion = 'BUSQUEDA' AND cantidad_registros = 0
                        """,
                        operador,
                        tipo)
                .get(0, Integer.class);
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(estado -> {
            siembra.execute("SET LOCAL ROLE svc_identidad");
            return acto.get();
        });
    }
}
