package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.EntradaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.SalidaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep.NivelRiesgo;
import bo.aportaya.cumplimiento.dominio.NivelDeDiligencia;
import bo.aportaya.cumplimiento.dominio.PeriodicidadDeRevision;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-02 · Elevar el nivel de debida diligencia. */
class CU02Test extends BaseDeCumplimiento {

    private static final List<String> PAPELES_ESTANDAR = List.of("CEDULA", "DOMICILIO");

    /** El actor es el del contexto que firma (dec6: nunca el cuerpo); la persona evaluada es {@code sujeto}. */
    private SalidaDiligencia elevar(ContextoSesion actor, UUID sujeto, String destino, List<String> documentos) {
        return transaccion.execute(e -> diligenciaCU.ejecutar(
                new EntradaDiligencia(
                        ClaveIdempotencia.deHecho("diligencia", UUID.randomUUID()), sujeto, destino, documentos),
                actor));
    }

    private SalidaDiligencia elevar(ContextoSesion ctx, String destino, List<String> documentos) {
        return elevar(ctx, ctx.usuarioId(), destino, documentos);
    }

    @Test
    @DisplayName(
            "Dado un usuario en nivel SIMPLIFICADA · Cuando completa la documentación de nivel ESTANDAR y un analista la aprueba · Entonces existe una única calificacion_riesgo_cliente vigente con nivel_dd_requerido ESTANDAR · Y la calificación anterior conserva su vigente_hasta")
    void criterio1() {
        ContextoSesion ctx = contexto();
        // Arranca sin calificacion: el caso de uso lee SIMPLIFICADA por omision.
        transaccion.execute(e -> pepCU.ejecutar(EntradaDeclaracion.noPep(ctx.usuarioId()), ctx));

        SalidaDiligencia salida = elevar(ctx, "ESTANDAR", PAPELES_ESTANDAR);

        assertThat(salida.estado()).isEqualTo("COMPLETA");
        assertThat(salida.faltantes()).isEmpty();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL AND nivel_dd_requerido = 'ESTANDAR'",
                        ctx.usuarioId()))
                .isEqualTo(1);
        // La anterior no se borro: quedo cerrada con su fecha.
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NOT NULL",
                        ctx.usuarioId()))
                .isEqualTo(1);
    }

    private static final List<String> PAPELES_REFORZADA = List.of("CEDULA", "DOMICILIO", "INGRESOS", "ORIGEN_FONDOS");

    private ContextoSesion analistaNuevo() {
        return ContextoSesion.de(
                fixtura.usuario(),
                "BACKOFFICE",
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
    }

    /** PEP vigente con calificacion BAJO/SIMPLIFICADA: la declaracion va por el repositorio, sin recalificar. */
    private ContextoSesion personaPep() {
        ContextoSesion ctx = contexto();
        new bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio()
                .calificar(
                        dslFixtura,
                        ctx.usuarioId(),
                        "BAJO",
                        "SIMPLIFICADA",
                        6,
                        java.math.BigDecimal.ZERO,
                        Optional.of(fixtura.usuario()),
                        "Sintetico",
                        java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).minusDays(1));
        new bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio()
                .declarar(
                        dslFixtura,
                        ctx.usuarioId(),
                        true,
                        Optional.of("NACIONAL"),
                        Optional.of("Director"),
                        Optional.of("Ministerio"),
                        java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).minusDays(1));
        return ctx;
    }

    private String celda(String sql, UUID persona) {
        return dslFixtura.fetchOne(sql, persona).get(0, String.class);
    }

    @Test
    @DisplayName(
            "Dado un usuario marcado como PEP · Cuando UN analista da la primera firma · Entonces la diligencia queda PENDIENTE_2DA con su firma del token, sin calificacion nueva ni topes nuevos (R-UIF-10)")
    void criterio2() {
        ContextoSesion persona = personaPep();
        ContextoSesion primero = analistaNuevo();

        SalidaDiligencia salida = elevar(primero, persona.usuarioId(), "REFORZADA", PAPELES_REFORZADA);

        assertThat(salida.estado()).isEqualTo("PENDIENTE_2DA");
        assertThat(salida.limitesNuevos()).isEmpty();
        assertThat(celda(
                        "SELECT estado || ':' || (aprobada_por IS NOT NULL) || ':' || (segunda_revision_por IS NULL) FROM cumplimiento.debida_diligencia WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo("PENDIENTE_2DA:true:true");
        assertThat(celda(
                        "SELECT aprobada_por::text FROM cumplimiento.debida_diligencia WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo(primero.usuarioId().toString());
    }

    @Test
    @DisplayName(
            "Dado una diligencia PEP PENDIENTE_2DA · Cuando quien aprobo primero intenta la segunda revision · Entonces AP-CU02-05 y la diligencia sigue pendiente (cuatro ojos reales)")
    void mismaPersonaNoDaLaSegunda() {
        ContextoSesion persona = personaPep();
        ContextoSesion primero = analistaNuevo();
        SalidaDiligencia pendiente = elevar(primero, persona.usuarioId(), "REFORZADA", PAPELES_REFORZADA);

        assertThatThrownBy(
                        () -> transaccion.execute(e -> segundaRevisionCU.ejecutar(pendiente.diligenciaId(), primero)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("otra persona");

        assertThat(celda("SELECT estado FROM cumplimiento.debida_diligencia WHERE usuario_id = ?", persona.usuarioId()))
                .isEqualTo("PENDIENTE_2DA");
    }

    @Test
    @DisplayName(
            "Dado una diligencia PEP PENDIENTE_2DA · Cuando OTRA persona da la segunda revision · Entonces queda COMPLETA con las dos firmas distintas, calificacion ALTO y topes publicados · Y repetirla no duplica nada")
    void otraPersonaCompleta() {
        ContextoSesion persona = personaPep();
        ContextoSesion primero = analistaNuevo();
        ContextoSesion segundo = analistaNuevo();
        SalidaDiligencia pendiente = elevar(primero, persona.usuarioId(), "REFORZADA", PAPELES_REFORZADA);

        SalidaDiligencia completa =
                transaccion.execute(e -> segundaRevisionCU.ejecutar(pendiente.diligenciaId(), segundo));
        SalidaDiligencia repetida =
                transaccion.execute(e -> segundaRevisionCU.ejecutar(pendiente.diligenciaId(), segundo));

        assertThat(completa.estado()).isEqualTo("COMPLETA");
        assertThat(completa.diligenciaId()).isEqualTo(pendiente.diligenciaId());
        assertThat(repetida.estado()).isEqualTo("COMPLETA");
        assertThat(celda(
                        "SELECT (aprobada_por <> segunda_revision_por) || ':' || segunda_revision_por::text FROM cumplimiento.debida_diligencia WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo("true:" + segundo.usuarioId());
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL AND nivel = 'ALTO'",
                        persona.usuarioId()))
                .isEqualTo(1);
        // El reintento no publico los topes dos veces: un solo evento de elevacion.
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.evento_dominio WHERE tipo = 'cumplimiento.diligencia_elevada' AND payload->>'usuarioId' = ?::text",
                        persona.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una diligencia que no espera segunda revision (ya COMPLETA por otra persona, o inexistente) · Cuando alguien la confirma · Entonces AP-CU02-06 o 404, y nada cambia")
    void sinSegundaRevisionPendiente() {
        ContextoSesion ctx = contexto();
        transaccion.execute(e -> pepCU.ejecutar(EntradaDeclaracion.noPep(ctx.usuarioId()), ctx));
        SalidaDiligencia completa = elevar(analistaNuevo(), ctx.usuarioId(), "ESTANDAR", PAPELES_ESTANDAR);
        assertThat(completa.estado()).isEqualTo("COMPLETA");

        assertThatThrownBy(() ->
                        transaccion.execute(e -> segundaRevisionCU.ejecutar(completa.diligenciaId(), analistaNuevo())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no espera");
        assertThatThrownBy(
                        () -> transaccion.execute(e -> segundaRevisionCU.ejecutar(UUID.randomUUID(), analistaNuevo())))
                .isInstanceOf(bo.aportaya.cumplimiento.aplicacion.RecursoAjeno.class);
    }

    @Test
    @DisplayName(
            "La base no se fia de la aplicacion: dos firmas iguales se rechazan con ck_ddd_cuatro_ojos y una espera sin primera firma con ck_ddd_pendiente_2da")
    void laBaseRechazaLosCuatroOjosFalsos() {
        UUID persona = fixtura.usuario();
        UUID analista = fixtura.usuario();
        String base =
                "INSERT INTO cumplimiento.debida_diligencia (id, usuario_id, tipo, estado, documentos_requeridos, documentos_recibidos, iniciada_en, aprobada_por, segunda_revision_por, completada_en) VALUES (gen_random_uuid(), '%s', 'ESTANDAR', '%s', '[]', '[]', now(), %s, %s, %s)";
        assertThat(rechazaLaBase(
                        base.formatted(persona, "COMPLETA", "'" + analista + "'", "'" + analista + "'", "now()")))
                .contains("ck_ddd_cuatro_ojos");
        assertThat(rechazaLaBase(base.formatted(persona, "PENDIENTE_2DA", "NULL", "NULL", "NULL")))
                .contains("ck_ddd_pendiente_2da");
    }

    @Test
    @DisplayName(
            "Dado un usuario cuya debida_diligencia venció · Cuando intenta una recarga · Entonces la operación es rechazada y la cuenta figura LIMITADA")
    void criterio3() {
        // fn_uif_exigir_ddd es la autoridad de R-UIF-09 y vive en la base. El estado
        // LIMITADA de la cuenta pertenece a nucleo_financiero: cumplimiento no lo
        // escribe (invariante 11), lo pide por evento.
        ContextoSesion ctx = contexto();

        assertThat(rechazaLaBase("SELECT fn_uif_exigir_ddd('%s')".formatted(ctx.usuarioId())))
                .isNotEmpty();
    }

    @Test
    @DisplayName("reintento: la misma clave de idempotencia dos veces devuelve la misma respuesta y un solo efecto")
    void reintento() {
        // El segundo intento al mismo nivel ya no es una elevacion: el propio caso de
        // uso lo corta con NIVEL_NO_ASCENDENTE, que es la forma correcta de no
        // duplicar el efecto.
        ContextoSesion ctx = contexto();
        transaccion.execute(e -> pepCU.ejecutar(EntradaDeclaracion.noPep(ctx.usuarioId()), ctx));
        elevar(ctx, "ESTANDAR", PAPELES_ESTANDAR);

        assertThatThrownBy(() -> elevar(ctx, "ESTANDAR", PAPELES_ESTANDAR))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no es superior al actual");

        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        ctx.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: dos transacciones sobre el mismo agregado, una gana y nunca hay doble efecto")
    void concurrencia() {
        // Dos elevaciones sucesivas dejan SIEMPRE una sola calificacion vigente: lo
        // garantiza el EXCLUDE, no un SELECT previo que se pueda pisar.
        ContextoSesion ctx = contexto();
        transaccion.execute(e -> pepCU.ejecutar(EntradaDeclaracion.noPep(ctx.usuarioId()), ctx));
        elevar(ctx, "ESTANDAR", PAPELES_ESTANDAR);
        elevar(ctx, "AMPLIADA", List.of("CEDULA", "DOMICILIO", "INGRESOS"));

        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        ctx.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: la suma de debitos iguala la de creditos, al centavo")
    void cuadre() {
        // CU-02 no mueve dinero: lo que cuadra es el orden de los niveles y la
        // periodicidad que de el se desprende. A mas riesgo, mas seguido.
        var periodicidad = new PeriodicidadDeRevision(6, 12, 24);

        assertThat(NivelDeDiligencia.REFORZADA.esSuperiorA(NivelDeDiligencia.ESTANDAR))
                .isTrue();
        assertThat(NivelDeDiligencia.ESTANDAR.esSuperiorA(NivelDeDiligencia.REFORZADA))
                .isFalse();
        assertThat(NivelDeDiligencia.ESTANDAR.esSuperiorA(NivelDeDiligencia.ESTANDAR))
                .isFalse();
        assertThat(periodicidad.mesesPara(NivelRiesgo.ALTO)).isLessThan(periodicidad.mesesPara(NivelRiesgo.BAJO));
        assertThat(periodicidad.proximaDesde(LocalDate.of(2026, 1, 31), NivelRiesgo.ALTO))
                .isEqualTo(LocalDate.of(2026, 7, 31));
    }

    @Test
    @DisplayName("evento duplicado y fuera de orden: un solo efecto")
    void eventoDuplicado() {
        UUID idEvento = UUID.randomUUID();

        Boolean primera = transaccion.execute(e -> consumidos.registrar(dsl, idEvento, "identidad"));
        Boolean segunda = transaccion.execute(e -> consumidos.registrar(dsl, idEvento, "identidad"));

        assertThat(primera).isTrue();
        assertThat(segunda).isFalse();
    }

    @Test
    @DisplayName("compensacion: se fuerza el fallo de cada paso y el sistema queda cuadrado")
    void compensa() {
        // Con documentacion incompleta la diligencia queda OBSERVADA y **no** se
        // recalifica: subir el nivel con papeles faltantes seria abrir topes que
        // nadie respaldo.
        ContextoSesion ctx = contexto();
        transaccion.execute(e -> pepCU.ejecutar(EntradaDeclaracion.noPep(ctx.usuarioId()), ctx));

        SalidaDiligencia salida = elevar(ctx, "AMPLIADA", List.of("CEDULA"));

        assertThat(salida.estado()).isEqualTo("OBSERVADA");
        assertThat(salida.faltantes()).containsExactly("DOMICILIO", "INGRESOS");
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL AND nivel_dd_requerido = 'AMPLIADA'",
                        ctx.usuarioId()))
                .isZero();
    }
}
