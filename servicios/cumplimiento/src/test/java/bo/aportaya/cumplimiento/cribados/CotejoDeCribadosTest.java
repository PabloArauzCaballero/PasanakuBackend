package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.Cotejo.Resultado;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDeCotejo;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.infraestructura.ConfiguracionDeFuenteDeListas;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasNoConfigurada;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * MKT Ola 2 · CU-143 (L3.H2.M1): el atomo {@link NombreNormalizado}, el {@link Cotejo} y el DOBLE DECLARADO
 * {@link FuenteDeListasDoble} en los tres niveles del contrato de {@link FuenteDeListas} (regla 65): aceptado (sin
 * coincidencia), limite (coincidencia exacta con otra grafia, difusa por una letra, mismo NIT, umbral justo) e
 * invalido (lista no disponible → falla cerrado; umbral fuera de rango). Todos los nombres son SINTETICOS.
 */
class CotejoDeCribadosTest {

    private static final CriteriosDeCotejo CRITERIOS = CriteriosSinteticos.VALORES;
    private static final String REGISTROS =
            "Empresa Sintetica Restringida SRL|9990001;Comercial Ficticia de Prueba SA|";

    private static Cotejo.Instantanea vigentes() {
        return new FuenteDeListasDoble(true, "DOBLE-PRUEBA", REGISTROS, "").vigentes();
    }

    private static Cotejo.Veredicto cotejar(String nombre, String nit) {
        return Cotejo.cotejar(NombreNormalizado.de(nombre), nit, vigentes(), CRITERIOS);
    }

    // ---- NombreNormalizado

    @Test
    @DisplayName("acentos, enie, mayusculas y puntos: «Ñandú S.R.L.» es «nandu srl»")
    void normalizaAcentosYPuntos() {
        assertThat(NombreNormalizado.de("Ñandú S.R.L.").valor()).isEqualTo("nandu srl");
        assertThat(NombreNormalizado.de("Ñandú S.R.L.")).isEqualTo(NombreNormalizado.de("NANDU   srl"));
    }

    @Test
    @DisplayName("el resto de la puntuacion se vuelve un solo espacio y se recortan los bordes")
    void puntuacionComoEspacio() {
        assertThat(NombreNormalizado.de("  Gómez-Arce & Cía, (Bolivia)  ").valor())
                .isEqualTo("gomez arce cia bolivia");
    }

    @Test
    @DisplayName("solo puntuacion: el nombre queda vacio y no coincide con nada")
    void soloPuntuacion() {
        NombreNormalizado vacio = NombreNormalizado.de("-.,;");
        assertThat(vacio.estaVacio()).isTrue();
        assertThat(Cotejo.cotejar(vacio, null, vigentes(), CRITERIOS).resultado())
                .isEqualTo(Resultado.SIN_COINCIDENCIA);
    }

    @Test
    @DisplayName("el valor nunca se filtra por toString (regla 90.2.1)")
    void noSeFiltra() {
        assertThat(NombreNormalizado.de("Empresa Sintetica").toString()).doesNotContain("empresa");
        assertThat(new Cotejo.Registro(NombreNormalizado.de("Empresa Sintetica"), "9990001").toString())
                .doesNotContain("9990001");
    }

    @Test
    @DisplayName("similitud: identico 1, una letra en nueve ~0,89, ambos vacios 1")
    void similitud() {
        assertThat(NombreNormalizado.de("nandu").similitudCon(NombreNormalizado.de("NANDÚ")))
                .isEqualTo(1.0);
        assertThat(NombreNormalizado.de("abcdefghi").similitudCon(NombreNormalizado.de("abcdefghx")))
                .isCloseTo(8.0 / 9.0, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(NombreNormalizado.de("").similitudCon(NombreNormalizado.de("...")))
                .isEqualTo(1.0);
    }

    // ---- nivel aceptado

    @Test
    @DisplayName("aceptado: una contraparte que no esta en las listas → SIN_COINCIDENCIA con 0")
    void sinCoincidencia() {
        Cotejo.Veredicto veredicto = cotejar("Panaderia Sintetica del Sur SRL", "1234567");
        assertThat(veredicto.resultado()).isEqualTo(Resultado.SIN_COINCIDENCIA);
        assertThat(veredicto.coincidencias()).isZero();
    }

    // ---- nivel limite

    @Test
    @DisplayName("limite: el mismo nombre con otra grafia (acentos, mayusculas, puntos) → COINCIDENCIA_POTENCIAL")
    void coincidenciaExactaNormalizada() {
        Cotejo.Veredicto veredicto = cotejar("EMPRESA SINTÉTICA RESTRINGIDA S.R.L.", null);
        assertThat(veredicto.resultado()).isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
        assertThat(veredicto.coincidencias()).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: una letra de diferencia supera el umbral → coincidencia difusa")
    void coincidenciaDifusa() {
        assertThat(cotejar("Comercial Ficticia de Prueva SA", "").resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
    }

    @Test
    @DisplayName("limite: el mismo NIT con otro nombre coincide; NIT en blanco no cuenta")
    void mismoNit() {
        assertThat(cotejar("Otro Nombre Cualquiera", "9990001").resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
        assertThat(cotejar("Otro Nombre Cualquiera", "  ").resultado()).isEqualTo(Resultado.SIN_COINCIDENCIA);
    }

    @Test
    @DisplayName("limite: el documento de una persona coincide aunque cambien guiones, mayusculas o el complemento")
    void mismoDocumentoDeUnaPersona() {
        assertThat(contra("AB1234567", "ab-1234567")).isEqualTo(1);
        assertThat(contra("1234567", "1234567-1A")).isEqualTo(1);
        assertThat(contra("1234567-1A", "1234567")).isEqualTo(1);
        assertThat(contra("1234567", "1234567LP")).isEqualTo(1);
        assertThat(contra("1234567", "12345671A")).as("complemento sin guion").isEqualTo(1);
        assertThat(contra("1234567", "123456789A")).as("otro numero con letra").isZero();
        assertThat(contra("XZ9871", "xz-9871")).as("menos de cinco digitos").isEqualTo(1);
        assertThat(contra("AB1234567", "CD1234567")).as("otro pasaporte").isZero();
        assertThat(contra("1234567-1A", "1234567-2B"))
                .as("otro complemento: mismo numero, lo revisa una persona (condicion 125)")
                .isEqualTo(1);
        assertThat(contra("1234567", "12345678")).as("otro numero").isZero();
        assertThat(contra("---", "-")).as("sin documento no hay coincidencia").isZero();
        assertThat(contra("1234567", null)).isZero();
    }

    /** Coincidencias de alguien con ese documento contra una lista que tiene otro nombre y este documento. */
    private static int contra(String enLaLista, String documento) {
        var lista = new Cotejo.Instantanea(
                List.of(new Cotejo.Registro(NombreNormalizado.de("Persona Inventada en Lista"), enLaLista)),
                "V1",
                true);
        return Cotejo.cotejar(NombreNormalizado.de("Otra Distinta"), documento, lista, CRITERIOS)
                .coincidencias();
    }

    @Test
    @DisplayName("limite: el umbral es inclusivo (similitud igual al umbral coincide) y 1,0 exige igualdad")
    void umbralInclusivo() {
        Cotejo.Instantanea una =
                new Cotejo.Instantanea(List.of(new Cotejo.Registro(NombreNormalizado.de("abcd"), null)), "V1", true);
        // una letra en cuatro: similitud exactamente 0,75
        assertThat(Cotejo.cotejar(NombreNormalizado.de("abcx"), null, una, conUmbral(0.75))
                        .resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
        assertThat(Cotejo.cotejar(NombreNormalizado.de("abcx"), null, una, conUmbral(1.0))
                        .resultado())
                .isEqualTo(Resultado.SIN_COINCIDENCIA);
    }

    private static CriteriosDeCotejo conUmbral(double umbral) {
        return new CriteriosDeCotejo(
                umbral,
                CRITERIOS.reglasFuerte(),
                CRITERIOS.reglasARevisar(),
                CRITERIOS.palabrasSinPeso(),
                CRITERIOS.diasDeVigenciaDelDescarte());
    }

    @Test
    @DisplayName("limite: cuenta todas las coincidencias, no solo la primera")
    void cuentaTodas() {
        Cotejo.Instantanea dos = new Cotejo.Instantanea(
                List.of(
                        new Cotejo.Registro(NombreNormalizado.de("Alfa Sintetica"), null),
                        new Cotejo.Registro(NombreNormalizado.de("ALFA SINTÉTICA"), "1")),
                "V1",
                true);
        assertThat(Cotejo.cotejar(NombreNormalizado.de("alfa sintetica"), null, dos, CRITERIOS)
                        .coincidencias())
                .isEqualTo(2);
    }

    @Test
    @DisplayName("limite: el doble sin registros configurados nunca coincide y deja su version")
    void dobleVacio() {
        Cotejo.Instantanea vacia = new FuenteDeListasDoble(true, "DOBLE-VACIO", "", "").vigentes();
        assertThat(vacia.registros()).isEmpty();
        assertThat(vacia.versiones()).isEqualTo("DOBLE-VACIO");
        assertThat(new FuenteDeListasDoble(true, "V", " ; ;", "").vigentes().registros())
                .isEmpty();
    }

    // ---- nivel invalido

    @Test
    @DisplayName("invalido: lista no disponible → ListasNoDisponibles (falla cerrado)")
    void listaNoDisponible() {
        FuenteDeListasDoble caida = new FuenteDeListasDoble(false, "V", REGISTROS, "");
        assertThatThrownBy(caida::vigentes).isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
    }

    @Test
    @DisplayName("invalido: un umbral fuera de (0, 1] es un error de configuracion")
    void umbralInvalido() {
        assertThatThrownBy(() -> conUmbral(0.0)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> conUmbral(1.01)).isInstanceOf(IllegalStateException.class);
    }

    // ---- R0-H9: las palabras sin peso y el orden de las palabras no evaden el cotejo (nivel limite)

    @Test
    @DisplayName("R0-H9 · limite: con o sin una palabra sin peso → COINCIDENCIA_POTENCIAL")
    void sinPalabraSinPeso() {
        assertThat(cotejarContra("Alfa Beta Gamma ZZQ", "Alfa Beta Gamma").resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
        assertThat(cotejarContra("Alfa Beta Gamma ZZQ", "Alfa Beta Gamma ZZ Ejemplo")
                        .resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
    }

    @Test
    @DisplayName("R0-H9 · limite: las palabras en otro orden → COINCIDENCIA_POTENCIAL")
    void otroOrden() {
        assertThat(cotejarContra("Alfa Beta Gamma ZZQ", "Gamma Alfa Beta ZZQ").resultado())
                .isEqualTo(Resultado.COINCIDENCIA_POTENCIAL);
    }

    @Test
    @DisplayName("R0-H9 · nucleo: quita las palabras sin peso como palabra entera y ordena las demas")
    void nucleo() {
        var sinPeso = CRITERIOS.palabrasSinPeso();
        assertThat(NombreNormalizado.de("Gamma Alfa Beta Z.Z.Q.").nucleo(sinPeso))
                .isEqualTo("alfa beta gamma");
        assertThat(NombreNormalizado.de("Casazzq Ficticia ZZQ").nucleo(sinPeso)).isEqualTo("casazzq ficticia");
        assertThat(NombreNormalizado.de("ZZ Ejemplo").nucleo(sinPeso)).isEmpty();
    }

    @Test
    @DisplayName("R0-H9 · aceptado: compartir solo una palabra sin peso sigue SIN_COINCIDENCIA")
    void mismaPalabraOtroNombre() {
        assertThat(cotejarContra("Alfa Beta Gamma ZZQ", "Delta Epsilon ZZQ").resultado())
                .isEqualTo(Resultado.SIN_COINCIDENCIA);
        assertThat(cotejarContra("Alfa Beta Gamma ZZQ", "ZZQ").resultado()).isEqualTo(Resultado.SIN_COINCIDENCIA);
    }

    private static Cotejo.Veredicto cotejarContra(String enLaLista, String consultado) {
        var lista =
                new Cotejo.Instantanea(List.of(new Cotejo.Registro(NombreNormalizado.de(enLaLista), null)), "V1", true);
        return Cotejo.cotejar(NombreNormalizado.de(consultado), null, lista, CRITERIOS);
    }

    // ---- R0-H2: sin habilitar el doble, la fuente falla cerrado

    @Test
    @DisplayName("R0-H2 · sin cumplimiento.cribado.doble.habilitado la fuente es la no configurada y falla cerrado")
    void sinDobleHabilitadoFallaCerrado() {
        FuenteDeListas fuente = ConfiguracionDeFuenteDeListas.elegir(false, true, "V", REGISTROS, "");
        assertThat(fuente).isInstanceOf(FuenteDeListasNoConfigurada.class);
        assertThatThrownBy(fuente::vigentes).isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
    }

    @Test
    @DisplayName("R0-H2 · con el doble habilitado (local/pruebas) se usa el doble declarado")
    void conDobleHabilitado() {
        FuenteDeListas fuente = ConfiguracionDeFuenteDeListas.elegir(true, true, "V", REGISTROS, "");
        assertThat(fuente).isInstanceOf(FuenteDeListasDoble.class);
        assertThat(fuente.vigentes().versiones()).isEqualTo("V");
    }
}
