package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.AperturaDeCuenta;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H4.S3.M4 (AMB-F11) · el alta CU-01 con el documento en {@code kyc}: la app no cambia, identidad reenvia el documento
 * por la API interna de kyc, y el orden deja lo irreversible al final.
 *
 * <p>kyc es el DOBLE declarado {@link KycEnMemoria} (regla 65): estas pruebas cubren la parte de identidad —que
 * pregunta, cuando escribe y como compensa— en los tres niveles del contrato. La base de identidad es PostgreSQL real.
 * El contrato real de kyc lo prueban sus propias pruebas; la integracion de punta a punta es H4.S3.M6.
 */
class CU01DocumentoEnKycTest extends BaseDeCU01 {

    @AfterEach
    void kycSano() {
        kyc.reponer();
    }

    private String estadoDe(UUID usuario) {
        return dsl.fetchOne("SELECT estado FROM identidad.usuario WHERE id = ?", usuario)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "Dado un alta con documento · Cuando se registra · Entonces la cuenta queda PENDIENTE_VERIFICACION y el documento queda registrado en kyc")
    void altaConDocumentoRegistraEnKyc() {
        var salida = registrar("+59177130001", "1300001");

        assertThat(salida.estado()).isEqualTo(AperturaDeCuenta.PENDIENTE_VERIFICACION);
        assertThat(estadoDe(salida.usuarioId())).isEqualTo("PENDIENTE_VERIFICACION");
        assertThat(kyc.tieneDocumentoDe(salida.usuarioId())).isTrue();
        // El hash con pimienta viaja; el numero en claro no existe fuera de la peticion.
        assertThat(kyc.documentoDe(salida.usuarioId()).hashNumero()).hasSize(64).doesNotContain("1300001");
    }

    @Test
    @DisplayName(
            "rechaza: un documento que ya tiene otra cuenta: el MISMO AP-CU01-03 campo documento y no se crea nada")
    void documentoRepetidoMismoErrorQueAntes() {
        registrar("+59177130002", "1300002");
        long usuariosAntes = usuariosTotales();
        long eventosAntes = eventosDeTipo("identidad.usuario_registrado");

        assertThatThrownBy(() -> registrar("+59177130003", "1300002"))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU01-03");
                    assertThat(e.detalle()).containsEntry("campo", "documento");
                });
        assertThat(usuariosTotales()).isEqualTo(usuariosAntes);
        assertThat(eventosDeTipo("identidad.usuario_registrado")).isEqualTo(eventosAntes);
    }

    @Test
    @DisplayName("rechaza: kyc no responde antes de escribir: AP-CU01-13 y no queda ni cuenta ni evento")
    void kycCaidoAntesDeEscribir() {
        kyc.caerse();
        long usuariosAntes = usuariosTotales();
        long eventosAntes = eventosDeTipo("identidad.usuario_registrado");

        assertThatThrownBy(() -> registrar("+59177130004", "1300004"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-13"));
        assertThat(usuariosTotales()).isEqualTo(usuariosAntes);
        assertThat(eventosDeTipo("identidad.usuario_registrado")).isEqualTo(eventosAntes);
    }

    @Test
    @DisplayName(
            "compensacion · kyc cae DESPUES de crear la cuenta: se reintenta una vez y la cuenta vuelve a INCOMPLETO_KYC")
    void kycCaeDespuesDeCrearLaCuenta() {
        kyc.caerseAlRegistrar();
        int registrosAntes = kyc.registros();

        var salida = registrar("+59177130005", "1300005");

        assertThat(salida.estado()).isEqualTo(AperturaDeCuenta.INCOMPLETO_KYC);
        assertThat(estadoDe(salida.usuarioId())).isEqualTo("INCOMPLETO_KYC");
        assertThat(hashDeLaCredencial(salida.usuarioId())).isPresent();
        assertThat(kyc.tieneDocumentoDe(salida.usuarioId())).isFalse();
        assertThat(kyc.registros()).isEqualTo(registrosAntes);
        // El evento ya salio con la cuenta (no se pierde); la persona envia su documento despues (CU-02 diferido).
        assertThat(eventosDe(salida.usuarioId(), "identidad.usuario_registrado"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "compensacion · otra alta gana el documento entre la pregunta y el registro: la cuenta queda INCOMPLETO_KYC")
    void otraAltaGanaElDocumentoEnElMedio() {
        kyc.ganarDocumentoEnElMedio();

        var salida = registrar("+59177130006", "1300006");

        assertThat(salida.estado()).isEqualTo(AperturaDeCuenta.INCOMPLETO_KYC);
        assertThat(estadoDe(salida.usuarioId())).isEqualTo("INCOMPLETO_KYC");
        assertThat(kyc.tieneDocumentoDe(salida.usuarioId())).isFalse();
    }
}
