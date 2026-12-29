import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { beforeEach, describe, expect, it } from 'vitest';
import { GATEWAY } from '../../../nucleo/gateway';
import { erroresInterceptor } from '../../../nucleo/errores.interceptor';
import { pulsar } from '../../sistemas/compartido/pruebas.apoyo';
import { DirectorioDeParticipantes } from './directorio-de-participantes';

// Datos sintéticos: ningún dato real de personas.
const USUARIO = '33333333-3333-4333-8333-333333333333';
const BUSQUEDA = 'http://gw/api/v1/identidad/participantes/busquedas';
const EXPORTACION = 'http://gw/api/v1/identidad/participantes/exportaciones';
const FILA = {
  usuarioId: USUARIO,
  codigoPublico: 'AP-SINT-01',
  nombreAbreviado: 'Persona S.',
  estado: 'ACTIVO',
  nivelKyc: 'BASICO',
  fechaRegistro: '2026-01-10T12:00:00Z',
  tieneRestriccion: false,
  tieneBloqueo: false,
  tieneMedidaEnCurso: true,
};
const MOTIVO = 'Ticket SOP-0001 de prueba';

function escribir(raiz: HTMLElement, etiqueta: string, valor: string): void {
  const campo = [...raiz.querySelectorAll('label')].find((l) => l.textContent?.includes(etiqueta));
  const input = raiz.querySelector<HTMLInputElement>(`#${campo?.getAttribute('for')}`)!;
  input.value = valor;
  input.dispatchEvent(new Event('input'));
}

const enviar = (raiz: HTMLElement) =>
  raiz.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));

describe('CU-134 · padrón: filtro, páginas y descarga', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(withInterceptors([erroresInterceptor])),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: 'http://gw/api/v1' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  it('padrón: filtra por estado y pagina por cursor (fecha y id de la última fila), ida y vuelta', async () => {
    const f = TestBed.createComponent(DirectorioDeParticipantes);
    await f.whenStable();
    escribir(f.nativeElement, 'Por qué consultas', MOTIVO);
    const estado = f.nativeElement.querySelector('select') as HTMLSelectElement;
    estado.value = 'ACTIVO';
    estado.dispatchEvent(new Event('change'));
    enviar(f.nativeElement);
    TestBed.tick();
    const primera = http.expectOne(BUSQUEDA);
    expect(primera.request.body).toEqual({ justificacion: MOTIVO, limite: 20, estado: 'ACTIVO' });
    const filas = Array.from({ length: 20 }, (_, i) => ({
      ...FILA,
      usuarioId: `00000000-0000-4000-8000-0000000000${10 + i}`,
      codigoPublico: `AP-SINT-${10 + i}`,
    }));
    primera.flush({ filas });
    await f.whenStable();

    pulsar(f.nativeElement, 'Siguiente');
    TestBed.tick();
    const segunda = http.expectOne(BUSQUEDA);
    expect(segunda.request.body.antesDeId).toBe('00000000-0000-4000-8000-000000000029');
    expect(segunda.request.body.antesDe).toBe(FILA.fechaRegistro);
    segunda.flush({ filas: [] });
    await f.whenStable();
    expect(f.nativeElement.textContent).toContain('Página 2');

    pulsar(f.nativeElement, 'Anterior');
    TestBed.tick();
    const vuelta = http.expectOne(BUSQUEDA);
    expect(vuelta.request.body.antesDeId).toBeUndefined();
    vuelta.flush({ filas: [FILA] });
  });

  it('descarga: sin justificación no pide el archivo; con ella lo pide al servidor con el estado elegido', async () => {
    const f = TestBed.createComponent(DirectorioDeParticipantes);
    await f.whenStable();
    pulsar(f.nativeElement, 'Descargar padrón');
    await f.whenStable();
    http.expectNone(EXPORTACION);
    expect(f.nativeElement.textContent).toContain('al menos 10 caracteres');
    escribir(f.nativeElement, 'Por qué consultas', MOTIVO);
    await f.whenStable();
    pulsar(f.nativeElement, 'Descargar padrón');
    const req = http.expectOne(EXPORTACION);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ justificacion: MOTIVO });
    req.flush(new Blob(['codigoPublico\n'], { type: 'text/csv' }));
  });

  it.each([
    ['cortado', 'codigoPublico\nAP-SINT-01\nAVISO: archivo recortado a 5000 filas. Hay mas participantes.\n', true],
    ['entero', 'codigoPublico\nAP-SINT-01\n', false],
  ])('descarga: un archivo %s avisa en pantalla solo si falta gente', async (_, csv, avisa) => {
    const f = TestBed.createComponent(DirectorioDeParticipantes);
    await f.whenStable();
    escribir(f.nativeElement, 'Por qué consultas', MOTIVO);
    await f.whenStable();
    pulsar(f.nativeElement, 'Descargar padrón');
    http.expectOne(EXPORTACION).flush(new Blob([csv], { type: 'text/csv' }));
    await new Promise((r) => setTimeout(r, 20));
    await f.whenStable();
    expect(f.nativeElement.textContent.includes('Se cortó en 5000 filas')).toBe(avisa);
  });

  it('descarga: al pasar el tope dice que es el tope, no un error genérico', async () => {
    const f = TestBed.createComponent(DirectorioDeParticipantes);
    await f.whenStable();
    escribir(f.nativeElement, 'Por qué consultas', MOTIVO);
    await f.whenStable();
    pulsar(f.nativeElement, 'Descargar padrón');
    http
      .expectOne(EXPORTACION)
      .flush(new Blob(['{"codigo":"AP-LIM-01"}']), { status: 429, statusText: 'Too Many Requests' });
    await new Promise((r) => setTimeout(r, 20));
    await f.whenStable();
    expect(f.nativeElement.textContent).toContain('tope de consultas por hora');
  });
});
