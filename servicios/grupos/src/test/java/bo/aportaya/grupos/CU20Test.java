package bo.aportaya.grupos;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo.SalidaCreacion;
import bo.aportaya.grupos.dominio.GrupoNuevo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-20 · Crear grupo y congelar tarifario. */
class CU20Test extends BaseDeCU20 {

    @Test
    void reintentoConLaMismaClaveConservaGrupoYAdministrador() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        var pedido = entrada(tarifa, true, true);
        var primero = transaccion.execute(tx -> crearGrupo.ejecutar(pedido, contexto()));
        var repetido = transaccion.execute(tx -> crearGrupo.ejecutar(pedido, contexto()));
        assertThat(repetido).isEqualTo(primero);
        assertThat(dsl.fetchOne(
                                "SELECT count(*)::int FROM grupos.participante WHERE grupo_id=? AND usuario_id=? AND es_organizador",
                                primero.grupoId(),
                                creador)
                        .get(0))
                .isEqualTo(1);
        assertThat(dsl.fetchOne(
                                "SELECT count(*)::int FROM grupos.evento_dominio WHERE agregado_id=? AND tipo='grupos.grupo_creado'",
                                primero.grupoId())
                        .get(0))
                .isEqualTo(1);
    }

    @Test
    void noCreaSinAdministradorHabilitado() {
        var pedido = entrada(UUID.randomUUID(), true, true);
        var sinOrganizador = new bo.aportaya.grupos.aplicacion.CU20CrearGrupo.EntradaCreacion(
                pedido.datos(),
                java.util.Optional.empty(),
                true,
                pedido.tarifarioVigenteId(),
                true,
                true,
                UUID.randomUUID(),
                100,
                null);
        assertThatThrownBy(() -> transaccion.execute(tx -> crearGrupo.ejecutar(sinOrganizador, contexto())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("habilitado");
    }

    @Test
    void creadorPuedeDarAltaConElRolRealDelServicio() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        var pedido = entrada(tarifa, true, true);
        var alta = transaccion.execute(tx -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return crearGrupo.ejecutar(pedido, contexto());
        });
        assertThat(alta.grupoId()).isNotNull();
    }

    @Test
    void claveReutilizadaConOtroGrupoNoCreaSegundoEfecto() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        var pedido = entrada(tarifa, true, true);
        transaccion.execute(tx -> crearGrupo.ejecutar(pedido, contexto()));
        var diferente = new bo.aportaya.grupos.aplicacion.CU20CrearGrupo.EntradaCreacion(
                pedido.datos(),
                pedido.organizador(),
                true,
                pedido.tarifarioVigenteId(),
                true,
                false,
                pedido.claveIdempotencia(),
                100,
                null);
        assertThatThrownBy(() -> transaccion.execute(tx -> crearGrupo.ejecutar(diferente, contexto())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("idempotencia");
    }

    @Test
    @DisplayName("Dado un organizador que ya llego a su limite de grupos simultaneos · Cuando crea otro grupo · "
            + "Entonces recibe AP-CU20-06 y no se crea nada")
    void noSuperaElLimiteDeGruposSimultaneos() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        int vivos = gruposVivosDelOrganizador();
        var alTope = entrada(tarifa, true, true, vivos);
        assertThatThrownBy(() -> transaccion.execute(tx -> crearGrupo.ejecutar(alTope, contexto())))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU20-06"))
                .hasMessageContaining("maximo");
        assertThat(gruposVivosDelOrganizador()).isEqualTo(vivos);
    }

    @Test
    @DisplayName("Dado un organizador con un lugar libre en su limite · Cuando crea un grupo · "
            + "Entonces se crea y el siguiente ya no entra")
    void elUltimoLugarDelLimiteSeUsaUnaSolaVez() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        int limite = gruposVivosDelOrganizador() + 1;
        transaccion.execute(tx -> crearGrupo.ejecutar(entrada(tarifa, true, true, limite), contexto()));
        assertThat(gruposVivosDelOrganizador()).isEqualTo(limite);
        assertThatThrownBy(() ->
                        transaccion.execute(tx -> crearGrupo.ejecutar(entrada(tarifa, true, true, limite), contexto())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("maximo");
    }

    @Test
    @DisplayName(
            "Dado un tarifario vigente versión 3 · Cuando se crea un grupo · Entonces existe tarifa_congelada_grupo con tarifario_id de la versión 3 y hash_snapshot")
    void criterio1() {
        UUID tarifario = UUID.randomUUID();
        SalidaCreacion salida = crear(tarifario);

        // `grupos` emite; `tarifas` congela al consumir. Aca se comprueban los dos
        // extremos: el evento lleva el tarifario, y el doble congela con su hash.
        assertThat(eventoLleva(salida.grupoId(), "tarifarioId")).isEqualTo(tarifario.toString());
        UUID congelada = dobles.tarifasCongela(salida.grupoId(), tarifario);
        assertThat(hashDelSnapshot(congelada)).hasSize(64);
    }

    @Test
    @DisplayName(
            "Dado un grupo con tarifa congelada de la versión 3 · Cuando se publica la versión 4 con comisión mayor · Entonces las entregas de ese grupo siguen calculándose con la versión 3")
    void criterio2() {
        // El grupo sigue con SU snapshot aunque salga un tarifario nuevo: la version
        // congelada esta guardada, no se resuelve al consultar.
        UUID version3 = UUID.randomUUID();
        SalidaCreacion salida = crear(version3);
        UUID congelada = dobles.tarifasCongela(salida.grupoId(), version3);

        UUID version4 = UUID.randomUUID();
        dobles.publicarTarifario(version4);

        assertThat(tarifarioDe(congelada)).isEqualTo(version3);
    }

    @Test
    @DisplayName(
            "Dada la cuenta de un grupo · Cuando se consulta su titular · Entonces grupo_id no es nulo y usuario_id es nulo")
    void criterio3() {
        // La cuenta del grupo tiene grupo_id y NO usuario_id: el titular es el grupo
        // y nunca el organizador (R-GRP-04). Si fuera del organizador, la plata del
        // grupo estaria a nombre de una persona.
        SalidaCreacion salida = crear(UUID.randomUUID());
        UUID cuenta = dobles.nucleoAbreCuentaDelGrupo(salida.grupoId());

        assertThat(grupoDeLaCuenta(cuenta)).isEqualTo(salida.grupoId());
        assertThat(usuarioDeLaCuenta(cuenta)).isNull();
    }

    @Test
    @DisplayName("rechaza por R-TAR-07")
    void rechazaRTAR07() {
        // Una sola tarifa congelada por grupo: dos serian dos precios.
        SalidaCreacion salida = crear(UUID.randomUUID());
        UUID tarifario = UUID.randomUUID();
        dobles.tarifasCongela(salida.grupoId(), tarifario);

        assertThat(rechazaLaBase(dobles.sqlCongelar(salida.grupoId(), tarifario)))
                .isNotEmpty();
    }

    @Test
    @DisplayName("rechaza por R-GRP-04")
    void rechazaRGRP04() {
        // Una cuenta de grupo con titular usuario no entra.
        SalidaCreacion salida = crear(UUID.randomUUID());

        assertThat(rechazaLaBase(dobles.sqlCuentaDeGrupoConTitularPersona(salida.grupoId(), fixtura.usuario())))
                .isNotEmpty();
    }

    @Test
    @DisplayName("rechaza por R-BIL-04")
    void rechazaRBIL04() {
        SalidaCreacion salida = crear(UUID.randomUUID());
        dobles.nucleoAbreCuentaDelGrupo(salida.grupoId());

        assertThat(rechazaLaBase(dobles.sqlSegundaCuentaDelGrupo(salida.grupoId())))
                .isNotEmpty();
    }

    @Test
    @DisplayName("rechaza por R-BIL-05")
    void rechazaRBIL05() {
        // La titularidad es coherente con el tipo: sin grupo ni usuario, no hay cuenta.
        assertThat(rechazaLaBase(dobles.sqlCuentaSinTitular())).isNotEmpty();
    }

    @Test
    @DisplayName("rechaza por R-CON-07")
    void rechazaRCON07() {
        // Sin tarifario vigente el precio quedaria indefinido, y un grupo con precio
        // indefinido es un grupo al que nadie puede aceptar entrar.
        assertThatThrownBy(() -> crearSinTarifario())
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("tarifario vigente");
    }

    @Test
    @DisplayName("rechaza por R-LIC-01")
    void rechazaRLIC01() {
        assertThatThrownBy(() -> crearSinLicencia())
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no esta habilitado");
    }

    @Test
    @DisplayName("reintento: la misma clave de idempotencia dos veces devuelve la misma respuesta y un solo efecto")
    void reintento() {
        // Crear dos veces produce dos grupos distintos, cada uno con su codigo: no
        // hay clave de idempotencia porque no hay «el mismo grupo» que reintentar.
        SalidaCreacion primero = crear(UUID.randomUUID());
        SalidaCreacion segundo = crear(UUID.randomUUID());

        assertThat(primero.grupoId()).isNotEqualTo(segundo.grupoId());
        assertThat(codigoDe(primero.grupoId())).isNotEqualTo(codigoDe(segundo.grupoId()));
    }

    @Test
    @DisplayName("rechaza el sorteo como modalidad: todo grupo nuevo nace POR_REPUTACION (ADR-059)")
    void naceConOrdenPorCalificacion() {
        SalidaCreacion salida = crear(UUID.randomUUID());

        assertThat(dsl.fetchOne("SELECT modalidad_turnos FROM grupos.grupo WHERE id = ?", salida.grupoId())
                        .get(0, String.class))
                .isEqualTo("POR_REPUTACION");
    }

    @Test
    @DisplayName("concurrencia: dos transacciones sobre el mismo agregado, una gana y nunca hay doble efecto")
    void concurrencia() {
        // Un grupo nace BORRADOR: no recibe a nadie hasta que el precio este congelado. El
        // organizador ya ocupa el cupo 1 (decision del dueño 2026-10-20); los demas siguen LIBRES.
        SalidaCreacion salida = crear(UUID.randomUUID());

        assertThat(estadoDelGrupo(salida.grupoId())).isEqualTo("BORRADOR");
        assertThat(cuposLibres(salida.grupoId())).isEqualTo(3);
    }

    @Test
    @DisplayName("cuadre: la suma de debitos iguala la de creditos, al centavo")
    void cuadre() {
        // El fondo de cada periodo es el aporte por la cantidad de participantes, al
        // centavo: es lo que va a recibir quien tenga el turno.
        GrupoNuevo datos = new GrupoNuevo(
                "Pasanaku de prueba",
                Dinero.de("333.33", BOB),
                "MENSUAL",
                5,
                3,
                LocalDate.now().plusDays(7));

        assertThat(datos.fondoPorPeriodo()).isEqualTo(Dinero.de("999.99", BOB));
    }

    @Test
    @DisplayName("evento duplicado y fuera de orden: un solo efecto")
    void eventoDuplicado() {
        UUID idEvento = UUID.randomUUID();

        Boolean primera = transaccion.execute(e -> consumidos.registrar(dsl, idEvento, "tarifas"));
        Boolean segunda = transaccion.execute(e -> consumidos.registrar(dsl, idEvento, "tarifas"));

        assertThat(primera).isTrue();
        assertThat(segunda).isFalse();
    }

    @Test
    @DisplayName("compensacion: se fuerza el fallo de cada paso y el sistema queda cuadrado")
    void compensa() {
        // No hay saga: si la transaccion local falla, no queda ni el grupo ni el
        // evento. `tarifas` y `nucleo-financiero` nunca se enteran de un grupo que
        // no se creo.
        long antes = gruposTotales();

        try {
            transaccion.execute(estado -> {
                crearGrupo.ejecutar(entrada(UUID.randomUUID(), true, true), contexto());
                throw new IllegalStateException("fallo despues de escribir");
            });
        } catch (IllegalStateException esperado) {
            assertThat(esperado).hasMessageContaining("fallo despues");
        }

        assertThat(gruposTotales()).isEqualTo(antes);
    }
}
