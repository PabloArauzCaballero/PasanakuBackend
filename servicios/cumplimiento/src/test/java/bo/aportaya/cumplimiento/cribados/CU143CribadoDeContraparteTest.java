package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * MKT Ola 2 · CU-143 (lado cumplimiento, L3.H2.M2): cribar, consultar y resolver contra PostgreSQL REAL.
 *
 * <p>Las listas son el DOBLE DECLARADO {@link FuenteDeListasDoble} con registros SINTETICOS (regla 65, A2-11): lo que
 * se verifica aca es el caso de uso y la base (idempotencia por indice unico, R-UIF-14 en la escritura, outbox), no
 * el contenido de las listas reales, que todavia no estan importadas.
 */
class CU143CribadoDeContraparteTest {

    private static final String REGISTROS =
            "Empresa Sintetica Restringida SRL|9990001;Comercial Ficticia de Prueba SA|";
    private static final AtomicInteger TELEFONO = new AtomicInteger(31_000_000);

    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;
    private static CU143CribarContraparte cribar;
    private static CU143CribarContraparte cribarSinListas;
    private static CU143ConsultarCribado consultar;
    private static CU143ResolverCribado resolver;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        DSLContext dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(fuente, SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        Datos datos = new Datos(dsl);
        CribadosRepositorio repositorio = new CribadosRepositorio();
        cribar = new CU143CribarContraparte(
                datos, repositorio, new FuenteDeListasDoble(true, "DOBLE-PRUEBA", REGISTROS), Reloj.delSistema(), 0.9);
        cribarSinListas = new CU143CribarContraparte(
                datos, repositorio, new FuenteDeListasDoble(false, "DOBLE-PRUEBA", REGISTROS), Reloj.delSistema(), 0.9);
        BitacoraDeCribados bitacora = new BitacoraDeCribados();
        consultar = new CU143ConsultarCribado(datos, repositorio, bitacora, Reloj.delSistema());
        resolver =
                new CU143ResolverCribado(datos, repositorio, bitacora, new Outbox("cumplimiento"), Reloj.delSistema());
    }

    // ---- armado

    private static ContextoSesion publicidad() {
        return ContextoSesion.de(
                UUID.randomUUID(),
                "SERVICIO_PUBLICIDAD",
                new Traza(UUID.randomUUID().toString()));
    }

    private static ContextoSesion oficial(UUID usuario) {
        return ContextoSesion.de(
                usuario, "OFICIAL_CUMPLIMIENTO", new Traza(UUID.randomUUID().toString()));
    }

    /** Un usuario real (sintetico): {@code resuelto_por} tiene FK a {@code identidad.usuario}. */
    private static UUID usuario() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Oficial', 'Sintetico', ?, DATE '1985-01-01', 'ACTIVO', 'BASICO',
                        'es', 'America/La_Paz', now())
                """,
                id,
                "CRB-" + id.toString().substring(0, 8),
                "+591" + TELEFONO.incrementAndGet());
        return id;
    }

    private static FichaDeCribado cribarCon(UUID clave, UUID referencia, String razonSocial, String nit) {
        return transaccion.execute(t -> cribar.ejecutar(
                clave, new CU143CribarContraparte.Entrada(referencia, razonSocial, nit, null), publicidad()));
    }

    private static FichaDeCribado coincidencia() {
        return cribarCon(UUID.randomUUID(), UUID.randomUUID(), "EMPRESA SINTÉTICA RESTRINGIDA S.R.L.", null);
    }

    private static Optional<FichaDeCribado> resolverCon(UUID cribadoId, String decision, UUID oficial) {
        return resolverCon(cribadoId, decision, "homonimo sin relacion", oficial);
    }

    private static Optional<FichaDeCribado> resolverCon(
            UUID cribadoId, String decision, String fundamento, UUID oficial) {
        return transaccion.execute(t -> resolver.ejecutar(cribadoId, decision, fundamento, oficial(oficial)));
    }

    /** Filas de {@code comun.bitacora_evento} del cribado con esa accion. */
    private static int bitacora(UUID cribadoId, String accion) {
        return dslFixtura.fetchCount(DSL.selectFrom("comun.bitacora_evento")
                .where("entidad = 'cribado_contraparte' AND entidad_id = ? AND accion = ?", cribadoId, accion));
    }

    private static Optional<FichaDeCribado> leer(UUID cribadoId) {
        Optional<FichaDeCribado> leida = transaccion.execute(t -> consultar.ejecutar(cribadoId, publicidad()));
        return leida;
    }

    private static int filasPorClave(UUID clave) {
        return dslFixtura.fetchCount(
                DSL.table("cumplimiento.cribado_contraparte"),
                DSL.field("clave_idempotencia").eq("CRIBADO:" + clave));
    }

    private static int eventosResueltos(UUID cribadoId) {
        return dslFixtura.fetchCount(
                DSL.table("cumplimiento.evento_dominio"),
                DSL.field("tipo")
                        .eq("cumplimiento.cribado_resuelto")
                        .and(DSL.field("agregado_id").eq(cribadoId)));
    }

    // ---- cribar

    @Test
    @DisplayName(
            "Dada una empresa que no esta en las listas · Cuando publicidad la criba · Entonces SIN_COINCIDENCIA, 0 coincidencias y la version del doble")
    void sinCoincidencia() {
        UUID referencia = UUID.randomUUID();
        FichaDeCribado ficha = cribarCon(UUID.randomUUID(), referencia, "Panaderia Sintetica del Sur SRL", "1234567");
        assertThat(ficha.resultado()).isEqualTo("SIN_COINCIDENCIA");
        assertThat(ficha.coincidencias()).isZero();
        assertThat(ficha.referenciaId()).isEqualTo(referencia);
        assertThat(ficha.versionesListas()).isEqualTo("DOBLE-PRUEBA");
        assertThat(ficha.resueltoEn()).isNull();
    }

    @Test
    @DisplayName(
            "Dado un nombre con acentos, mayusculas y puntos que esta en la lista · Entonces COINCIDENCIA_POTENCIAL")
    void coincidenciaNormalizada() {
        FichaDeCribado ficha = coincidencia();
        assertThat(ficha.resultado()).isEqualTo("COINCIDENCIA_POTENCIAL");
        assertThat(ficha.coincidencias()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado el mismo NIT con otro nombre · Entonces COINCIDENCIA_POTENCIAL")
    void coincidenciaPorNit() {
        FichaDeCribado ficha = cribarCon(UUID.randomUUID(), UUID.randomUUID(), "Nombre Distinto SA", "9990001");
        assertThat(ficha.resultado()).isEqualTo("COINCIDENCIA_POTENCIAL");
    }

    @Test
    @DisplayName(
            "Dada la misma clave · Cuando publicidad repite el pedido (aunque cambie el cuerpo) · Entonces el mismo cribado y una sola fila")
    void idempotentePorClave() {
        UUID clave = UUID.randomUUID();
        UUID referencia = UUID.randomUUID();
        FichaDeCribado primero = cribarCon(clave, referencia, "Panaderia Sintetica SRL", null);
        FichaDeCribado segundo = cribarCon(clave, referencia, "EMPRESA SINTETICA RESTRINGIDA SRL", null);
        assertThat(segundo.cribadoId()).isEqualTo(primero.cribadoId());
        assertThat(segundo.resultado()).isEqualTo("SIN_COINCIDENCIA");
        assertThat(filasPorClave(clave)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dados dos pedidos SIMULTANEOS con la misma clave · Entonces una sola fila y el mismo cribado (el indice unico decide)")
    void concurrenteMismaClave() throws Exception {
        UUID clave = UUID.randomUUID();
        UUID referencia = UUID.randomUUID();
        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            List<Future<FichaDeCribado>> resultados = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Callable<FichaDeCribado> pedido = () -> {
                    largada.await();
                    return cribarCon(clave, referencia, "Panaderia Sintetica SRL", null);
                };
                resultados.add(hilos.submit(pedido));
            }
            largada.countDown();
            UUID a = resultados.get(0).get().cribadoId();
            UUID b = resultados.get(1).get().cribadoId();
            assertThat(a).isEqualTo(b);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(filasPorClave(clave)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un cribado · Entonces la fila NO guarda la razon social ni el NIT (solo resultado, cantidad y versiones)")
    void noPersisteNombresNiNit() {
        UUID clave = UUID.randomUUID();
        cribarCon(clave, UUID.randomUUID(), "Razon Social Testigo Unica SRL", "7771234");
        String fila = dslFixtura
                .fetchOne(
                        "SELECT row_to_json(c)::text FROM cumplimiento.cribado_contraparte c WHERE clave_idempotencia = ?",
                        "CRIBADO:" + clave)
                .get(0, String.class)
                .toLowerCase(java.util.Locale.ROOT);
        assertThat(fila).doesNotContain("testigo").doesNotContain("7771234");
    }

    @Test
    @DisplayName("Dadas las listas no disponibles · Cuando publicidad criba · Entonces falla cerrado y NO queda fila")
    void listasNoDisponibles() {
        UUID clave = UUID.randomUUID();
        assertThatThrownBy(() -> transaccion.execute(t -> cribarSinListas.ejecutar(
                        clave,
                        new CU143CribarContraparte.Entrada(UUID.randomUUID(), "Panaderia SRL", null, null),
                        publicidad())))
                .isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
        assertThat(filasPorClave(clave)).isZero();
    }

    // ---- consultar

    @Test
    @DisplayName("Dado un cribado · Cuando se consulta · Entonces vuelve el mismo; un id inexistente → vacio (404)")
    void consultar() {
        FichaDeCribado ficha = coincidencia();
        Optional<FichaDeCribado> leida = leer(ficha.cribadoId());
        assertThat(leida).get().extracting(FichaDeCribado::resultado).isEqualTo("COINCIDENCIA_POTENCIAL");
        assertThat(leer(UUID.randomUUID())).isEmpty();
    }

    // ---- resolver (R-UIF-14)

    @Test
    @DisplayName(
            "Dada una coincidencia potencial · Cuando el oficial la descarta · Entonces DESCARTADA con quien y cuando, y UN evento cribado_resuelto sin el fundamento")
    void resolverUnaVez() {
        FichaDeCribado ficha = coincidencia();
        UUID oficial = usuario();
        FichaDeCribado resuelto =
                resolverCon(ficha.cribadoId(), "DESCARTADA", oficial).orElseThrow();
        assertThat(resuelto.resultado()).isEqualTo("DESCARTADA");
        assertThat(resuelto.resueltoEn()).isNotNull();
        UUID quien = dslFixtura
                .fetchOne("SELECT resuelto_por FROM cumplimiento.cribado_contraparte WHERE id = ?", ficha.cribadoId())
                .get(0, UUID.class);
        assertThat(quien).isEqualTo(oficial);
        assertThat(eventosResueltos(ficha.cribadoId())).isEqualTo(1);
        String carga = dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM cumplimiento.evento_dominio WHERE tipo = 'cumplimiento.cribado_resuelto' AND agregado_id = ?",
                        ficha.cribadoId())
                .get(0, String.class);
        assertThat(carga)
                .contains(ficha.referenciaId().toString())
                .contains("DESCARTADA")
                .doesNotContain("homonimo");
    }

    @Test
    @DisplayName(
            "Dada una coincidencia ya resuelta · Cuando se resuelve otra vez · Entonces 409 AP-CU143-10 y sigue un solo evento")
    void segundaResolucion() {
        FichaDeCribado ficha = coincidencia();
        UUID oficial = usuario();
        resolverCon(ficha.cribadoId(), "CONFIRMADA", oficial);
        assertThatThrownBy(() -> resolverCon(ficha.cribadoId(), "DESCARTADA", oficial))
                .isInstanceOf(CU143ResolverCribado.Conflicto.class)
                .extracting(e -> ((CU143ResolverCribado.Conflicto) e).codigo().valor())
                .isEqualTo("AP-CU143-10");
        assertThat(leer(ficha.cribadoId()))
                .get()
                .extracting(FichaDeCribado::resultado)
                .isEqualTo("CONFIRMADA");
        assertThat(eventosResueltos(ficha.cribadoId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dados dos oficiales SIMULTANEOS sobre la misma coincidencia · Entonces gana uno, el otro 409 y hay un solo evento")
    void dosOficialesALaVez() throws Exception {
        FichaDeCribado ficha = coincidencia();
        UUID uno = usuario();
        UUID otro = usuario();
        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        int exitos = 0;
        int conflictos = 0;
        try {
            List<Future<String>> resultados = new ArrayList<>();
            for (UUID oficial : List.of(uno, otro)) {
                resultados.add(hilos.submit(() -> {
                    largada.await();
                    try {
                        resolverCon(ficha.cribadoId(), "DESCARTADA", oficial);
                        return "OK";
                    } catch (CU143ResolverCribado.Conflicto e) {
                        return e.codigo().valor();
                    }
                }));
            }
            largada.countDown();
            for (Future<String> r : resultados) {
                if ("OK".equals(r.get())) {
                    exitos++;
                } else if ("AP-CU143-10".equals(r.get())) {
                    conflictos++;
                }
            }
        } finally {
            hilos.shutdownNow();
        }
        assertThat(exitos).isEqualTo(1);
        assertThat(conflictos).isEqualTo(1);
        assertThat(eventosResueltos(ficha.cribadoId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un cribado SIN_COINCIDENCIA · Cuando el oficial lo quiere resolver · Entonces 409 AP-CU143-11 y nada cambia")
    void nadaQueResolver() {
        FichaDeCribado ficha = cribarCon(UUID.randomUUID(), UUID.randomUUID(), "Panaderia Limpia SRL", null);
        assertThatThrownBy(() -> resolverCon(ficha.cribadoId(), "DESCARTADA", usuario()))
                .isInstanceOf(CU143ResolverCribado.Conflicto.class)
                .extracting(e -> ((CU143ResolverCribado.Conflicto) e).codigo().valor())
                .isEqualTo("AP-CU143-11");
        assertThat(eventosResueltos(ficha.cribadoId())).isZero();
    }

    @Test
    @DisplayName("Dado un cribado inexistente · Cuando el oficial lo resuelve · Entonces vacio (404) y ningun evento")
    void resolverInexistente() {
        UUID inexistente = UUID.randomUUID();
        assertThat(resolverCon(inexistente, "DESCARTADA", usuario())).isEmpty();
        assertThat(eventosResueltos(inexistente)).isZero();
    }

    @Test
    @DisplayName("Dada una decision fuera del contrato · Entonces se rechaza antes de escribir")
    void decisionInvalida() {
        FichaDeCribado ficha = coincidencia();
        assertThatThrownBy(() -> resolverCon(ficha.cribadoId(), "SIN_COINCIDENCIA", usuario()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(leer(ficha.cribadoId()))
                .get()
                .extracting(FichaDeCribado::resultado)
                .isEqualTo("COINCIDENCIA_POTENCIAL");
    }

    @Test
    @DisplayName("R-UIF-14 en la base: un UPDATE directo a CONFIRMADA sin quien ni cuando lo rechaza la restriccion")
    void restriccionEnLaBase() {
        FichaDeCribado ficha = coincidencia();
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE cumplimiento.cribado_contraparte SET resultado = 'CONFIRMADA' WHERE id = ?",
                        ficha.cribadoId()))
                .hasMessageContaining("ck_cribado_contraparte_resuelto");
    }

    // ---- R0: rastro del fundamento (H1), reintento (H8) y lectura (H14)

    @Test
    @DisplayName(
            "R0-H1 · Dada una resolucion con fundamento · Entonces queda UNA fila en comun.bitacora_evento con el oficial, la correlacion y el fundamento")
    void fundamentoEnLaBitacora() {
        FichaDeCribado ficha = coincidencia();
        UUID oficial = usuario();
        String marca = "homonimo R0FUNDAMENTO" + UUID.randomUUID();
        resolverCon(ficha.cribadoId(), "DESCARTADA", marca, oficial).orElseThrow();
        var fila = dslFixtura.fetchOne(
                """
                SELECT actor_usuario_id, actor_rol, origen, valor_nuevo->>'fundamento' AS fundamento,
                       valor_nuevo->>'resultado' AS resultado, correlation_id
                  FROM comun.bitacora_evento
                 WHERE entidad = 'cribado_contraparte' AND entidad_id = ? AND accion = 'CAMBIO_ESTADO'
                """,
                ficha.cribadoId());
        assertThat(fila).isNotNull();
        assertThat(fila.get("actor_usuario_id", UUID.class)).isEqualTo(oficial);
        assertThat(fila.get("actor_rol", String.class)).isEqualTo("OFICIAL_CUMPLIMIENTO");
        assertThat(fila.get("origen", String.class)).isEqualTo("PANEL_ADMIN");
        assertThat(fila.get("fundamento", String.class)).isEqualTo(marca);
        assertThat(fila.get("resultado", String.class)).isEqualTo("DESCARTADA");
        assertThat(fila.get("correlation_id", UUID.class)).isNotNull();
        assertThat(bitacora(ficha.cribadoId(), "CAMBIO_ESTADO")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R0-H8 · Dado el MISMO pedido repetido (mismo oficial, misma decision) · Entonces vuelve la ficha, un solo evento y una sola entrada de resolucion")
    void reintentoDelMismoPedido() {
        FichaDeCribado ficha = coincidencia();
        UUID oficial = usuario();
        FichaDeCribado primera =
                resolverCon(ficha.cribadoId(), "DESCARTADA", oficial).orElseThrow();
        FichaDeCribado repetida =
                resolverCon(ficha.cribadoId(), "DESCARTADA", oficial).orElseThrow();
        assertThat(repetida).isEqualTo(primera);
        assertThat(eventosResueltos(ficha.cribadoId())).isEqualTo(1);
        assertThat(bitacora(ficha.cribadoId(), "CAMBIO_ESTADO")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R0-H8 · Dada una coincidencia resuelta por un oficial · Cuando OTRO oficial pide la misma decision · Entonces 409 AP-CU143-10")
    void otroOficialMismaDecision() {
        FichaDeCribado ficha = coincidencia();
        resolverCon(ficha.cribadoId(), "DESCARTADA", usuario());
        UUID otro = usuario();
        assertThatThrownBy(() -> resolverCon(ficha.cribadoId(), "DESCARTADA", otro))
                .isInstanceOf(CU143ResolverCribado.Conflicto.class)
                .extracting(e -> ((CU143ResolverCribado.Conflicto) e).codigo().valor())
                .isEqualTo("AP-CU143-10");
    }

    @Test
    @DisplayName(
            "R0-H14 · Dado un cribado · Cuando se consulta · Entonces queda un ACCESO_DATOS en la bitacora; uno inexistente no deja nada")
    void lecturaConRastro() {
        FichaDeCribado ficha = coincidencia();
        assertThat(bitacora(ficha.cribadoId(), "ACCESO_DATOS")).isZero();
        leer(ficha.cribadoId());
        leer(ficha.cribadoId());
        assertThat(bitacora(ficha.cribadoId(), "ACCESO_DATOS")).isEqualTo(2);
        UUID inexistente = UUID.randomUUID();
        leer(inexistente);
        assertThat(bitacora(inexistente, "ACCESO_DATOS")).isZero();
    }
}
