package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * MKT Ola 2 · CU-143 (L3.H2.M2): cribar y consultar contra PostgreSQL REAL (idempotencia por indice unico, lectura con rastro).
 */
class CU143CribadoDeContraparteTest extends BaseDeCribados {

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
    @DisplayName(
            "Dado un control contra listas simuladas · Entonces la fila lo dice, no se puede borrar la marca, y una fila sin marca se lee como simulada")
    void marcaDeSimulada() {
        FichaDeCribado ficha = cribarCon(UUID.randomUUID(), UUID.randomUUID(), "Panaderia Sintetica SRL", "1234567");
        assertThat(ficha.listasSimuladas()).isTrue();
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT listas_simuladas FROM cumplimiento.cribado_contraparte WHERE id = ?",
                                ficha.cribadoId())
                        .get(0, Boolean.class))
                .isTrue();
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE cumplimiento.cribado_contraparte SET listas_simuladas = FALSE WHERE id = ?",
                        ficha.cribadoId()))
                .hasMessageContaining("R-UIF-14");
        UUID anterior = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.cribado_contraparte
                    (id, tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas, solicitado_por,
                     clave_idempotencia, creado_en)
                VALUES (?, 'PERSONA_JURIDICA', ?, 'SIN_COINCIDENCIA', 0, 'DOBLE-PRUEBA', 'SERVICIO_PUBLICIDAD', ?, now())
                """,
                anterior,
                UUID.randomUUID(),
                "CRIBADO:" + anterior);
        assertThat(new CribadosRepositorio()
                        .porId(dslFixtura, anterior)
                        .orElseThrow()
                        .listasSimuladas())
                .isTrue();
    }

    @Test
    @DisplayName(
            "Dado el nombre inventado que hace de fuente caida · Entonces falla cerrado sin fila, y otro nombre se controla")
    void fuenteCaidaPorNombre() {
        UUID clave = UUID.randomUUID();
        assertThatThrownBy(() -> cribarCon(clave, UUID.randomUUID(), "Empresa SINTÉTICA sin Fuente S.R.L.", "1234567"))
                .isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
        assertThat(new CribadosRepositorio().porClave(dslFixtura, "CRIBADO:" + clave))
                .isEmpty();
        assertThat(cribarCon(clave, UUID.randomUUID(), "Otra Empresa Sintetica SA", "1234567")
                        .resultado())
                .isEqualTo("SIN_COINCIDENCIA");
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
                        new CU143CribarContraparte.Entrada(UUID.randomUUID(), "Panaderia SRL", null, null, null, null),
                        publicidad())))
                .isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
        assertThat(filasPorClave(clave)).isZero();
    }

    // ---- representante legal (R1-1): los tres niveles del contrato

    private static FichaDeCribado cribarConRepresentante(String nombre, String documento) {
        return transaccion.execute(t -> cribar.ejecutar(
                UUID.randomUUID(),
                new CU143CribarContraparte.Entrada(
                        UUID.randomUUID(), "Panaderia Sintetica del Sur SRL", "1234567", usuario(), nombre, documento),
                publicidad()));
    }

    @Test
    @DisplayName(
            "CORRECTO · Dada una empresa limpia con un representante que NO esta en las listas · Entonces SIN_COINCIDENCIA")
    void representanteLimpio() {
        FichaDeCribado ficha = cribarConRepresentante("Maria Sintetica Rojas", "7654321");
        assertThat(ficha.resultado()).isEqualTo("SIN_COINCIDENCIA");
        assertThat(ficha.coincidencias()).isZero();
    }

    @Test
    @DisplayName(
            "CORRECTO · Dada una empresa limpia con un representante que SI esta en las listas (por nombre) · Entonces COINCIDENCIA_POTENCIAL")
    void representanteEnListaPorNombre() {
        FichaDeCribado ficha = cribarConRepresentante("COMERCIAL FICTICIA DE PRUEBA S.A.", null);
        assertThat(ficha.resultado()).isEqualTo("COINCIDENCIA_POTENCIAL");
        assertThat(ficha.coincidencias()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "LIMITE · Dado un representante cuyo DOCUMENTO esta en las listas con otro nombre · Entonces COINCIDENCIA_POTENCIAL")
    void representanteEnListaPorDocumento() {
        FichaDeCribado ficha = cribarConRepresentante("Nombre Totalmente Distinto", "9990001");
        assertThat(ficha.resultado()).isEqualTo("COINCIDENCIA_POTENCIAL");
    }

    @Test
    @DisplayName(
            "LIMITE · Dados empresa Y representante en las listas · Entonces las coincidencias se suman en un solo cribado (2)")
    void empresaYRepresentanteSeSuman() {
        FichaDeCribado ficha = transaccion.execute(t -> cribar.ejecutar(
                UUID.randomUUID(),
                new CU143CribarContraparte.Entrada(
                        UUID.randomUUID(),
                        "Empresa Sintetica Restringida SRL",
                        null,
                        usuario(),
                        "Comercial Ficticia de Prueba SA",
                        null),
                publicidad()));
        assertThat(ficha.coincidencias()).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "LIMITE · Dado un cribado SIN representante · Entonces solo se coteja la empresa (el nombre del representante se ignora)")
    void sinRepresentanteNoSeCotejaNada() {
        FichaDeCribado ficha = transaccion.execute(t -> cribar.ejecutar(
                UUID.randomUUID(),
                new CU143CribarContraparte.Entrada(
                        UUID.randomUUID(),
                        "Panaderia Sintetica SRL",
                        null,
                        null,
                        "Comercial Ficticia de Prueba SA",
                        null),
                publicidad()));
        assertThat(ficha.resultado()).isEqualTo("SIN_COINCIDENCIA");
    }

    @Test
    @DisplayName(
            "INVALIDO · Dado un representante declarado SIN nombre (nulo o en blanco) · Entonces AP-CU143-12 y NO queda fila: no se da por limpio")
    void representanteSinNombre() {
        for (String nombre : new String[] {null, "   "}) {
            UUID clave = UUID.randomUUID();
            assertThatThrownBy(() -> transaccion.execute(t -> cribar.ejecutar(
                            clave,
                            new CU143CribarContraparte.Entrada(
                                    UUID.randomUUID(), "Panaderia SRL", null, UUID.randomUUID(), nombre, null),
                            publicidad())))
                    .isInstanceOf(CU143CribarContraparte.RepresentanteSinDatos.class)
                    .extracting(e -> ((CU143CribarContraparte.RepresentanteSinDatos) e)
                            .codigo()
                            .valor())
                    .isEqualTo("AP-CU143-12");
            assertThat(filasPorClave(clave)).isZero();
        }
    }

    @Test
    @DisplayName("INVALIDO · Dado un representante y las listas caidas · Entonces 503 (falla cerrado) y sin fila")
    void representanteConListasCaidas() {
        UUID clave = UUID.randomUUID();
        assertThatThrownBy(() -> transaccion.execute(t -> cribarSinListas.ejecutar(
                        clave,
                        new CU143CribarContraparte.Entrada(
                                UUID.randomUUID(), "Panaderia SRL", null, UUID.randomUUID(), "Maria Sintetica", null),
                        publicidad())))
                .isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
        assertThat(filasPorClave(clave)).isZero();
    }

    @Test
    @DisplayName("Dado un cribado con representante · Entonces la fila NO guarda su nombre ni su documento")
    void noPersisteDatosDelRepresentante() {
        UUID clave = UUID.randomUUID();
        transaccion.execute(t -> cribar.ejecutar(
                clave,
                new CU143CribarContraparte.Entrada(
                        UUID.randomUUID(), "Panaderia SRL", null, usuario(), "Representante Testigo Unico", "5550123"),
                publicidad()));
        String fila = dslFixtura
                .fetchOne(
                        "SELECT row_to_json(c)::text FROM cumplimiento.cribado_contraparte c WHERE clave_idempotencia = ?",
                        "CRIBADO:" + clave)
                .get(0, String.class)
                .toLowerCase(java.util.Locale.ROOT);
        assertThat(fila).doesNotContain("testigo").doesNotContain("5550123");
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
}
