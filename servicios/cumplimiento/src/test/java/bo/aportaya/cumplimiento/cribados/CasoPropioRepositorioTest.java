package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPersonas;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.PersonasPorCribarRepositorio;
import bo.aportaya.cumplimiento.infraestructura.BandejasLftRepositorio;
import bo.aportaya.cumplimiento.infraestructura.CasoLftRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-UIF-26 · nadie de Cumplimiento ve ni decide lo suyo ni lo de alguien con quien tiene parte: no existe. SINTETICO. */
class CasoPropioRepositorioTest extends BaseDeCribados {

    /** Una persona con una coincidencia fuerte y las salidas frenadas; devuelve su cribado. */
    private static UUID coincidenciaDe(UUID persona) {
        var fuentes = new DoblesDelCribado();
        fuentes.persona(persona, "Persona Sintetica Listada", "1234567 LP", null);
        new CribarPersonas(
                        new Datos(dslServicio),
                        transaccion,
                        new CribadosRepositorio(),
                        new PersonasPorCribarRepositorio(),
                        freno,
                        frenos,
                        bitacora,
                        control,
                        new FuenteDeListasDoble(
                                true, "C-" + UUID.randomUUID(), "Persona Sintetica Listada|1234567 LP", ""),
                        fuentes,
                        fuentes,
                        Reloj.delSistema(),
                        "clave-sintetica-de-treinta-y-dos-o-mas",
                        0.9,
                        200,
                        50)
                .todas();
        return dslFixtura
                .fetchOne("SELECT id FROM cumplimiento.cribado_contraparte WHERE usuario_id = ?", persona)
                .get(0, UUID.class);
    }

    private static boolean frenada(UUID persona) {
        return dslFixtura
                .fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM cumplimiento.freno_de_salidas WHERE usuario_id = ? AND liberado_en IS NULL)",
                        persona)
                .get(0, Boolean.class);
    }

    private static Optional<FichaDeCribado> enTransaccion(Supplier<Optional<FichaDeCribado>> acto) {
        return transaccion.execute(t -> acto.get());
    }

    private static void noExistePara(UUID quien, UUID cribado) {
        assertThat(enTransaccion(() -> consultar.ejecutar(cribado, false, oficial(quien))))
                .isEmpty();
        assertThat(enTransaccion(() -> resolver.ejecutar(
                        cribado, "DESCARTADA", "no es, de verdad", "Consulta sintetica", oficial(quien))))
                .isEmpty();
        assertThat(enTransaccion(
                        () -> liberar.ejecutar(cribado, "homonimo verificado", "Expediente sintetico", oficial(quien))))
                .isEmpty();
    }

    @Test
    @DisplayName("quien trabaja en Cumplimiento no ve, no resuelve ni libera lo suyo: para esa persona no existe")
    void loPropio() {
        UUID persona = usuario();
        UUID suyo = coincidenciaDe(persona);
        noExistePara(persona, suyo);
        resolverCon(suyo, "DESCARTADA", usuario());
        noExistePara(persona, suyo);
        assertThat(frenada(persona)).isTrue();
        // Quien consulta por los socios tampoco ve el de una persona.
        assertThat(enTransaccion(() -> consultar.ejecutar(suyo, true, publicidad())))
                .isEmpty();
    }

    private static void enGrupo(UUID grupo, UUID usuario, String estado) {
        dslFixtura.execute(
                """
                INSERT INTO grupos.participante (grupo_id, usuario_id, estado, es_organizador, fecha_ingreso,
                                                 reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, false, now(), 50, 0, 0)
                """,
                grupo,
                usuario,
                estado);
    }

    private static UUID grupo() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.grupo
                    (id, codigo_publico, nombre, monto_aporte, moneda, periodicidad, dia_cobro,
                     num_periodos, cupos_totales, cupos_ocupados, fecha_inicio, fecha_fin_estimada,
                     estado, tipo_conformacion, modalidad_turnos, visibilidad, es_autogestionado,
                     requiere_kyc_minimo, reputacion_minima, dias_gracia, aplica_recargo_mora,
                     usa_fondo_garantia, porcentaje_fondo_garantia, quorum_decisiones)
                VALUES (?, ?, 'Grupo de prueba', 500.00, 'BOB', 'MENSUAL', 5, 3, 3, 1,
                        current_date, current_date + 90, 'ACTIVO', 'MANUAL_POR_INVITACION',
                        'SORTEO_ALEATORIO', 'PRIVADO', true, 'BASICO', 0, 3, true, false, 0, 0.600)
                """,
                id,
                "GP-" + id.toString().substring(0, 8));
        return id;
    }

    private static void representan(UUID... personas) {
        UUID socio = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.socio_comercial (id, razon_social, numero_documento, email_contacto, estado, creado_en)
                VALUES (?, 'Socio Sintetico', ?, 'socio@ejemplo.invalid', 'ACTIVO', now())
                """,
                socio,
                "NIT-" + socio.toString().substring(0, 12));
        for (UUID p : personas) {
            dslFixtura.execute(
                    """
                    INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por)
                    VALUES (?, ?, 'ACTIVO', 'VENTAS', ?)
                    """,
                    socio,
                    p,
                    p);
        }
    }

    @Test
    @DisplayName("quien comparte grupo o negocio con la persona tampoco; una postulacion no aparta a nadie")
    void conParte() {
        UUID persona = usuario();
        UUID delGrupo = usuario();
        UUID delNegocio = usuario();
        UUID postulante = usuario();
        UUID ajena = usuario();
        UUID grupo = grupo();
        enGrupo(grupo, persona, "ACTIVO");
        enGrupo(grupo, delGrupo, "RETIRADO");
        enGrupo(grupo, postulante, "POSTULANTE");
        representan(persona, delNegocio);
        UUID cribado = coincidenciaDe(persona);

        noExistePara(delGrupo, cribado);
        noExistePara(delNegocio, cribado);
        assertThat(enTransaccion(() -> consultar.ejecutar(cribado, false, oficial(postulante))))
                .isPresent();
        assertThat(resolverCon(cribado, "DESCARTADA", ajena)).isPresent();
        noExistePara(delGrupo, cribado);
        assertThat(frenada(persona)).isTrue();
        // La base lo impide aunque el codigo no lo haga.
        assertThatThrownBy(() -> dslFixtura.transaction(t -> {
                    t.dsl().execute("SELECT set_config('app.usuario_id', ?, true)", delGrupo.toString());
                    t.dsl()
                            .execute(
                                    "UPDATE cumplimiento.freno_de_salidas SET liberado_por = ?, liberado_en = now() WHERE origen_id = ?",
                                    delGrupo,
                                    cribado);
                }))
                .hasMessageContaining("otra persona");
        assertThat(enTransaccion(() ->
                        liberar.ejecutar(cribado, "homonimo verificado", "Expediente sintetico", oficial(usuario()))))
                .isPresent();
        assertThat(frenada(persona)).isFalse();
    }

    private static List<Integer> loQueVe(UUID quien) {
        return transaccion.execute(t -> new Datos(dslServicio).conContexto(oficial(quien), dsl -> {
            var conteo = control.contar(dsl);
            return List.of(
                    conteo.personas(),
                    conteo.fuertes(),
                    dsl.fetchCount(DSL.table("cumplimiento.cribado_contraparte")),
                    dsl.fetchCount(DSL.table("cumplimiento.freno_de_salidas")),
                    dsl.fetchCount(DSL.table("cumplimiento.caso_investigacion_lft")),
                    new BandejasLftRepositorio()
                            .casos(dsl, List.of("ABIERTO"), Optional.empty(), Optional.empty(), 5000)
                            .size());
        }));
    }

    @Test
    @DisplayName(
            "lo suyo no deja hueco: ve los mismos conteos y listados que antes de que existiera; los demas, uno mas")
    void sinHueco() {
        UUID persona = usuario();
        UUID ajena = usuario();
        var antes = loQueVe(persona);
        var antesAjena = loQueVe(ajena);
        UUID cribado = coincidenciaDe(persona);
        resolverCon(cribado, "CONFIRMADA", ajena);
        assertThat(loQueVe(persona)).isEqualTo(antes);
        assertThat(loQueVe(ajena).get(0)).isEqualTo(antesAjena.get(0) + 1);
        assertThat(loQueVe(ajena).getLast()).isEqualTo(antesAjena.getLast() + 1);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT analista_id FROM cumplimiento.caso_investigacion_lft WHERE usuario_id = ?",
                                persona)
                        .get(0, UUID.class))
                .isEqualTo(ajena);
        // Un caso que no puede ver igual frena lo que tiene que frenar.
        assertThat(transaccion.<Boolean>execute(t -> new Datos(dslServicio)
                        .conContexto(oficial(persona), dsl -> new CasoLftRepositorio().hayCasoAbiertoDe(dsl, persona))))
                .isTrue();
    }
}
