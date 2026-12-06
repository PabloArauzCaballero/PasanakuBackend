package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.socios.aplicacion.CU143AltaDeSocioConKyb.EntradaExpediente;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H2.S1.M1 · abrir el expediente KYB contra PostgreSQL real: unicidad de NIT/matricula e idempotencia por clave. */
class CU143AbrirExpedienteTest extends BaseDeSocios {

    @Test
    @DisplayName("reintento: la misma clave devuelve el mismo expediente y no crea otro socio")
    void mismaClaveMismoExpediente() {
        UUID operador = usuario();
        var e = entradaSintetica();
        String clave = UUID.randomUUID().toString();
        var una = cu143.abrir(e, clave, sesionDe(operador));
        var otra = cu143.abrir(e, clave, sesionDe(operador));
        assertThat(otra.ficha().socioId()).isEqualTo(una.ficha().socioId());
        assertThat(una.ficha().estado()).isEqualTo("BORRADOR");
        assertThat(una.ficha().estadoSocio()).isEqualTo("POSTULADO");
        assertThat(una.abiertoPorMi()).isTrue();
        assertThat(contar("SELECT count(*) FROM publicidad.socio_comercial WHERE numero_documento = ?", e.nit()))
                .isEqualTo(1);
        System.out.println("IDEMPOTENCIA | abrirExpedienteDeSocio x2 misma clave -> socioId="
                + una.ficha().socioId() + " / " + otra.ficha().socioId() + " socios con ese NIT=1");
    }

    @Test
    @DisplayName("rechaza un NIT ya registrado en otro socio (409 AP-CU143-01) y no crea nada")
    void nitRepetido() {
        UUID operador = usuario();
        var e = entradaSintetica();
        cu143.abrir(e, UUID.randomUUID().toString(), sesionDe(operador));
        var mismoNit = new EntradaExpediente(
                "Otro comercio",
                e.nit(),
                "SEPREC-OTRA-" + UUID.randomUUID().toString().substring(0, 6),
                e.domicilioLegal(),
                null,
                "otro@ejemplo.bo",
                null);
        assertThatThrownBy(() -> cu143.abrir(mismoNit, UUID.randomUUID().toString(), sesionDe(operador)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(409);
                    assertThat(x.codigo()).isEqualTo("AP-CU143-01");
                });
        assertThat(contar("SELECT count(*) FROM publicidad.socio_comercial WHERE numero_documento = ?", e.nit()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza una matrícula SEPREC ya registrada en otro socio (409 AP-CU143-01)")
    void matriculaRepetida() {
        UUID operador = usuario();
        var e = entradaSintetica();
        cu143.abrir(e, UUID.randomUUID().toString(), sesionDe(operador));
        var otra = entradaSintetica();
        var mismaMatricula = new EntradaExpediente(
                otra.razonSocial(),
                otra.nit(),
                e.matriculaSeprec(),
                otra.domicilioLegal(),
                null,
                otra.emailContacto(),
                null);
        assertThatThrownBy(() -> cu143.abrir(mismaMatricula, UUID.randomUUID().toString(), sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU143-01"));
    }

    @Test
    @DisplayName("rechaza la misma clave con otro cuerpo (422 AP-CU143-02)")
    void claveDeOtraOperacion() {
        UUID operador = usuario();
        String clave = UUID.randomUUID().toString();
        cu143.abrir(entradaSintetica(), clave, sesionDe(operador));
        assertThatThrownBy(() -> cu143.abrir(entradaSintetica(), clave, sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        x -> assertThat(x.codigo().valor()).isEqualTo("AP-CU143-02"));
    }
}
