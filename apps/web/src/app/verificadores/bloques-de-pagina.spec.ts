import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { GATEWAY } from '../nucleo/gateway'
import { BloquesDePagina } from './bloques-de-pagina'

async function montar() {
  TestBed.configureTestingModule({
    providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'https://gw.example' }],
  })
  const f = TestBed.createComponent(BloquesDePagina)
  f.componentRef.setInput('codigo', 'Kx7mPq2RtZ')
  f.detectChanges()
  TestBed.tick()
  return { f, http: TestBed.inject(HttpTestingController) }
}

describe('BloquesDePagina · CU-186', () => {
  it('escribe el texto como texto y cada botón apunta a nuestra dirección por identificador', async () => {
    const { f, http } = await montar()
    http.expectOne('https://gw.example/paginas-de-enlaces/publicas/Kx7mPq2RtZ').flush({
      bloques: [
        { id: 'b-titulo', posicion: 0, tipo: 'TITULO', texto: '<img src=x>' },
        { id: 'b-enlace', posicion: 1, tipo: 'ENLACE', texto: 'Cómo funciona' },
      ],
    })
    await f.whenStable()
    const nodo = f.nativeElement as HTMLElement
    expect(nodo.querySelector('h2')!.textContent).toContain('<img src=x>')
    expect(nodo.querySelector('img')).toBeNull()
    const boton = nodo.querySelector('a')!
    expect(boton.getAttribute('href')).toBe('https://gw.example/paginas-de-enlaces/publicas/Kx7mPq2RtZ/bloques/b-enlace')
    expect(boton.getAttribute('rel')).toBe('noreferrer')
    expect(await axe(nodo)).toHaveNoViolations()
  })

  it('una página que no está no muestra botones ni el error crudo', async () => {
    const { f, http } = await montar()
    http.expectOne(() => true).flush({ codigo: 'AP-CU186-09', mensaje: 'detalle interno' }, { status: 404, statusText: 'x' })
    await f.whenStable()
    expect(f.nativeElement.querySelector('a')).toBeNull()
    expect(f.nativeElement.textContent).not.toContain('detalle interno')
  })
})
