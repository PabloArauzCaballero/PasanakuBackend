package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** MKT Ola 2 · CU-143: el representante se coteja con la empresa, contra PostgreSQL REAL, y no se guarda quien es. */
class CU143CribadoDeRepresentanteTest extends BaseDeCribados {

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
}
