'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const PixApp = require('./app.js');
const PixEMV = require('./pix-emv.js');
const PixURL = require('./url-parser.js');

/** Codifica um objeto JSON em Base64URL sem padding. */
function toBase64Url(value) {
  return Buffer.from(String(value), 'utf8')
    .toString('base64')
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
}

/** Monta um hash `#p=...` a partir do objeto JSON. */
function encodePayload(payload) {
  return '#p=' + toBase64Url(JSON.stringify(payload));
}

/** Lê os campos TLV de um payload em um Map tag -> valor. */
function parseTlv(payload) {
  const fields = new Map();
  let i = 0;

  while (i < payload.length) {
    const tag = payload.slice(i, i + 2);
    const length = Number(payload.slice(i + 2, i + 4));
    const value = payload.slice(i + 4, i + 4 + length);

    assert.ok(!Number.isNaN(length), `TLV inválido na tag ${tag}`);
    fields.set(tag, value);
    i += 4 + length;
  }

  return fields;
}

test('formatCurrency exibe reais no padrão brasileiro', () => {
  assert.equal(PixApp.formatCurrency(150.5), 'R$ 150,50');
  assert.equal(PixApp.formatCurrency(0.5), 'R$ 0,50');
  assert.equal(PixApp.formatCurrency(1234567.89), 'R$ 1.234.567,89');
  assert.equal(PixApp.formatCurrency(10), 'R$ 10,00');
});

test('gera BR Code com valor e CRC a partir dos dados do link', () => {
  const payload = PixApp.buildPixPayload({
    k: '123e4567-e12b-12d1-a456-426655440000',
    n: 'Fulano de Tal',
    c: 'Brasília',
    v: 150.5
  });

  const fields = parseTlv(payload);

  assert.ok(payload.startsWith('000201'));
  assert.equal(fields.get('54'), '150.50');
  assert.equal(fields.get('59'), 'FULANO DE TAL');
  assert.equal(fields.get('60'), 'BRASILIA');
  assert.equal(payload.slice(-4), PixEMV.crc16(payload.slice(0, -4)));
});

test('integra o parser do hash com o gerador de payload', () => {
  const hash = encodePayload({
    k: 'pix@exemplo.com',
    n: 'José da Silva',
    c: 'São Paulo',
    v: 150.5
  });

  const result = PixURL.parseHash(hash);

  assert.equal(result.ok, true);

  const payload = PixApp.buildPixPayload(result.data);
  const fields = parseTlv(payload);

  assert.equal(fields.get('54'), '150.50');
  assert.equal(fields.get('60'), 'SAO PAULO');
  assert.equal(payload.slice(-4), PixEMV.crc16(payload.slice(0, -4)));
});

test('usa cidade padrão quando o link não informa cidade', () => {
  const payload = PixApp.buildPixPayload({
    k: 'pix@exemplo.com',
    n: 'Maria',
    c: '',
    v: 10
  });

  assert.equal(parseTlv(payload).get('60'), 'BRASIL');
  assert.equal(payload.slice(-4), PixEMV.crc16(payload.slice(0, -4)));
});

/** Espera as promessas e callbacks pendentes da cópia. */
function flush() {
  return new Promise((resolve) => setImmediate(resolve));
}

/** DOM mínimo para exercitar a integração no Node sem dependências. */
function createFakeDom(initialHash) {
  class FakeClassList {
    constructor() {
      this.values = new Set();
    }

    add(...names) {
      names.forEach((name) => this.values.add(name));
    }

    remove(...names) {
      names.forEach((name) => this.values.delete(name));
    }

    contains(name) {
      return this.values.has(name);
    }
  }

  class FakeElement {
    constructor(id) {
      this.id = id;
      this.hidden = false;
      this.disabled = false;
      this.textContent = '';
      this.value = '';
      this.attributes = new Map();
      this.classList = new FakeClassList();
      this.style = {};
      this.childNodes = [];
      this.listeners = new Map();
      this.selected = false;
    }

    get firstChild() {
      return this.childNodes[0] || null;
    }

    setAttribute(name, value) {
      this.attributes.set(name, String(value));
    }

    removeAttribute(name) {
      this.attributes.delete(name);
    }

    addEventListener(type, listener) {
      if (!this.listeners.has(type)) this.listeners.set(type, []);
      this.listeners.get(type).push(listener);
    }

    dispatch(type, event) {
      const listeners = this.listeners.get(type) || [];
      listeners.forEach((listener) => listener(event || {}));
    }

    appendChild(child) {
      child.parentNode = this;
      this.childNodes.push(child);
      return child;
    }

    removeChild(child) {
      const index = this.childNodes.indexOf(child);

      if (index !== -1) this.childNodes.splice(index, 1);
      child.parentNode = null;

      return child;
    }

    querySelector(selector) {
      if (selector !== '.qr-placeholder') return null;

      return this.childNodes.find((child) => child.className === 'qr-placeholder') || null;
    }

    cloneNode() {
      const clone = new FakeElement(this.id);

      clone.hidden = this.hidden;
      clone.disabled = this.disabled;
      clone.textContent = this.textContent;
      clone.className = this.className;
      clone.classList = new FakeClassList();

      this.classList.values.forEach((name) => clone.classList.add(name));
      this.childNodes.forEach((child) => clone.appendChild(child.cloneNode()));

      return clone;
    }

    focus() {
      this.focused = true;
    }

    select() {
      this.selected = true;
    }

    setSelectionRange(start, end) {
      this.selection = [start, end];
    }

    getContext() {
      return { fillStyle: '', fillRect() {} };
    }
  }

  const elements = new Map();
  const ids = [
    'checkout-view',
    'error-view',
    'error-title',
    'error-message',
    'amount',
    'receiver-name',
    'receiver-city',
    'city-row',
    'qr-code',
    'copy-button',
    'copy-button-label',
    'copy-status',
    'manual-copy',
    'pix-payload'
  ];

  ids.forEach((id) => elements.set(id, new FakeElement(id)));

  const placeholder = new FakeElement('qr-placeholder');

  placeholder.className = 'qr-placeholder';
  elements.get('qr-code').appendChild(placeholder);
  elements.get('error-view').hidden = true;
  elements.get('manual-copy').hidden = true;

  const body = new FakeElement('body');
  const windowListeners = new Map();

  const document = {
    readyState: 'complete',
    title: '',
    body,
    execCommand: () => false,
    getElementById(id) {
      return elements.get(id) || null;
    },
    createElement(tag) {
      const element = new FakeElement(tag);

      document.created.push(element);
      return element;
    },
    getSelection() {
      return null;
    },
    addEventListener() {},
    created: []
  };

  const window = {
    location: { hash: initialHash },
    addEventListener(type, listener) {
      windowListeners.set(type, listener);
    },
    dispatchHashChange(hash) {
      window.location.hash = hash;
      windowListeners.get('hashchange')();
    }
  };

  return { elements, document, window };
}

test('atualiza a cobrança ao trocar o hash, limpa dados e protege o feedback', async () => {
  const firstHash = encodePayload({
    k: '123e4567-e12b-12d1-a456-426655440000',
    n: 'Fulano de Tal',
    c: 'Brasília',
    v: 150.5
  });
  const secondHash = encodePayload({
    k: 'pix@exemplo.com',
    n: 'Ciclana',
    c: 'Rio de Janeiro',
    v: 42.75
  });
  const thirdHash = encodePayload({
    k: 'pix@exemplo.com',
    n: 'Maria',
    c: 'São Paulo',
    v: 10
  });
  const { elements, document, window } = createFakeDom(firstHash);
  const originalNavigator = Object.getOwnPropertyDescriptor(globalThis, 'navigator');
  const originalDocument = globalThis.document;
  const originalWindow = globalThis.window;
  const copies = [];

  Object.defineProperty(globalThis, 'navigator', {
    configurable: true,
    writable: true,
    value: {
      clipboard: {
        writeText(text) {
          return new Promise((resolve, reject) => {
            copies.push({ text, resolve, reject });
          });
        }
      }
    }
  });
  globalThis.document = document;
  globalThis.window = window;

  try {
    PixApp.init();

    assert.equal(elements.get('checkout-view').hidden, false);
    assert.equal(elements.get('error-view').hidden, true);
    assert.equal(elements.get('amount').textContent, 'R$ 150,50');
    assert.equal(elements.get('receiver-name').textContent, 'Fulano de Tal');
    assert.equal(elements.get('receiver-city').textContent, 'Brasília');
    assert.equal(elements.get('copy-button').disabled, false);

    // A primeira cópia fica pendente para a cobrança de R$ 150,50.
    elements.get('copy-button').dispatch('click');
    assert.equal(copies.length, 1);
    assert.match(copies[0].text, /5406150\.50/);

    window.dispatchHashChange(secondHash);

    assert.equal(elements.get('amount').textContent, 'R$ 42,75');
    assert.equal(elements.get('receiver-name').textContent, 'Ciclana');
    assert.equal(elements.get('receiver-city').textContent, 'Rio de Janeiro');
    assert.equal(elements.get('copy-button-label').textContent, 'Copiar Código Pix');
    assert.equal(elements.get('copy-button').classList.contains('is-copied'), false);
    assert.notEqual(elements.get('copy-status').textContent, 'Código copiado!');

    // A segunda cópia conclui com sucesso para a cobrança atual.
    elements.get('copy-button').dispatch('click');
    assert.equal(copies.length, 2);
    assert.match(copies[1].text, /540542\.75/);
    copies[1].resolve();
    await flush();

    assert.equal(elements.get('copy-button-label').textContent, 'Código copiado!');
    assert.equal(elements.get('copy-status').textContent, 'Código copiado!');

    // A rejeição atrasada da primeira cópia não pode acionar o fallback nem
    // sobrescrever o clipboard da cobrança atual com o payload anterior.
    const createdBeforeReject = document.created.length;
    copies[0].reject(new Error('falha tardia'));
    await flush();

    assert.equal(document.created.length, createdBeforeReject);
    assert.equal(elements.get('copy-button-label').textContent, 'Código copiado!');
    assert.equal(elements.get('copy-status').textContent, 'Código copiado!');

    // Sem Clipboard API e sem execCommand, o código aparece para cópia manual.
    navigator.clipboard = undefined;
    document.execCommand = () => false;
    elements.get('copy-button').dispatch('click');
    await flush();

    assert.equal(elements.get('manual-copy').hidden, false);
    assert.equal(elements.get('pix-payload').value.startsWith('000201'), true);
    assert.match(elements.get('pix-payload').value, /540542\.75/);
    assert.match(elements.get('pix-payload').value, /59\d{2}CICLANA/);
    assert.equal(elements.get('pix-payload').selected, true);

    // Hash inválido limpa o checkout, o campo manual e o payload anterior.
    window.dispatchHashChange('#p=%%%');

    assert.equal(elements.get('checkout-view').hidden, true);
    assert.equal(elements.get('error-view').hidden, false);
    assert.equal(elements.get('error-title').textContent, 'Link inválido');
    assert.equal(elements.get('amount').textContent, 'R$ 0,00');
    assert.equal(elements.get('receiver-name').textContent, '—');
    assert.equal(elements.get('manual-copy').hidden, true);
    assert.equal(elements.get('pix-payload').value, '');
    assert.equal(elements.get('copy-button').disabled, true);

    // Link expirado também usa a tela de erro e mantém os dados limpos.
    window.dispatchHashChange(
      encodePayload({ k: 'k', n: 'Maria', v: 10, exp: 1609459200 })
    );

    assert.equal(elements.get('error-title').textContent, 'Link expirado');
    assert.equal(elements.get('pix-payload').value, '');

    // Uma nova cobrança volta a renderizar e o fallback de execCommand funciona.
    window.dispatchHashChange(thirdHash);
    document.execCommand = () => true;
    elements.get('copy-button').dispatch('click');
    await flush();

    assert.equal(elements.get('checkout-view').hidden, false);
    assert.equal(elements.get('error-view').hidden, true);
    assert.equal(elements.get('amount').textContent, 'R$ 10,00');
    assert.equal(elements.get('manual-copy').hidden, true);
    assert.equal(elements.get('copy-button-label').textContent, 'Código copiado!');
    assert.equal(elements.get('copy-status').textContent, 'Código copiado!');

    const copiedTextarea = document.created[document.created.length - 1];

    assert.match(copiedTextarea.value, /540510\.00/);
    assert.match(copiedTextarea.value, /59\d{2}MARIA/);
  } finally {
    if (originalNavigator) {
      Object.defineProperty(globalThis, 'navigator', originalNavigator);
    }
    if (originalDocument === undefined) {
      delete globalThis.document;
    } else {
      globalThis.document = originalDocument;
    }
    if (originalWindow === undefined) {
      delete globalThis.window;
    } else {
      globalThis.window = originalWindow;
    }
  }
});
