'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const PixURL = require('./url-parser.js');

/** Codifica texto/bytes em Base64URL sem padding. */
function toBase64Url(value) {
  const buffer = Buffer.isBuffer(value) ? value : Buffer.from(String(value), 'utf8');

  return buffer
    .toString('base64')
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
}

/** Monta um hash `#p=...` a partir do objeto JSON. */
function encodePayload(payload) {
  return '#p=' + toBase64Url(JSON.stringify(payload));
}

const VALID_PAYLOAD = {
  k: 'pix@exemplo.com',
  n: 'José da Silva',
  c: 'São Paulo',
  v: 150.5
};

const FUTURE_SECONDS = Math.floor(Date.UTC(2030, 0, 1) / 1000);
const FUTURE_MS = Date.UTC(2030, 0, 1);
const NOW_2029 = Date.UTC(2029, 0, 1);

test('decodifica um hash válido completo', () => {
  const hash = encodePayload({ ...VALID_PAYLOAD, exp: FUTURE_SECONDS });
  const result = PixURL.parseHash(hash, { now: NOW_2029 });

  assert.equal(result.ok, true);
  assert.deepEqual(result.data, {
    k: 'pix@exemplo.com',
    n: 'José da Silva',
    c: 'São Paulo',
    v: 150.5,
    exp: FUTURE_MS
  });
});

test('aceita hash sem "#", com parâmetros extras e sem expiração', () => {
  const encoded = toBase64Url(JSON.stringify(VALID_PAYLOAD));

  for (const hash of [
    'p=' + encoded,
    '#foo=1&p=' + encoded,
    '#p=' + encoded + '&bar=2'
  ]) {
    const result = PixURL.parseHash(hash);
    assert.equal(result.ok, true, `hash deveria ser válido: ${hash}`);
    assert.equal(result.data.exp, null);
  }
});

test('cidade e expiração são opcionais', () => {
  for (const c of [undefined, null]) {
    const payload = { k: 'k', n: 'Maria', v: 10 };

    if (c !== undefined) payload.c = c;

    const result = PixURL.parseHash(encodePayload(payload));

    assert.equal(result.ok, true);
    assert.equal(result.data.c, '');
    assert.equal(result.data.exp, null);
  }
});

test('aceita exp em milissegundos e em ISO 8601', () => {
  const ms = PixURL.parseHash(
    encodePayload({ ...VALID_PAYLOAD, exp: FUTURE_MS }),
    { now: NOW_2029 }
  );
  const iso = PixURL.parseHash(
    encodePayload({ ...VALID_PAYLOAD, exp: '2030-01-01T00:00:00Z' }),
    { now: NOW_2029 }
  );

  assert.equal(ms.ok, true);
  assert.equal(ms.data.exp, FUTURE_MS);
  assert.equal(iso.ok, true);
  assert.equal(iso.data.exp, FUTURE_MS);
});

test('rejeita hash sem o parâmetro "p"', () => {
  for (const hash of ['', '#', '#p=', '#x=abc', '#outra=coisa']) {
    const result = PixURL.parseHash(hash);
    assert.equal(result.ok, false);
    assert.equal(result.reason, 'missing');
    assert.match(result.error, /par[âa]metro "p"/i);
  }
});

test('rejeita hash corrompido (Base64URL, UTF-8 ou JSON inválidos)', () => {
  const corruptedHashes = [
    '#p=%%%',
    '#p=AAAAA', // resto 1 é impossível em Base64
    '#p=' + toBase64Url('isto não é json'),
    '#p=' + toBase64Url('[]'),
    '#p=' + toBase64Url('null'),
    '#p=' + toBase64Url(Buffer.from([0xff, 0xfe]))
  ];

  for (const hash of corruptedHashes) {
    const result = PixURL.parseHash(hash);
    assert.equal(result.ok, false, `hash deveria falhar: ${hash}`);
    assert.equal(result.reason, 'corrupted');
  }
});

test('rejeita link expirado (segundos, milissegundos e instante exato)', () => {
  const expiredSeconds = Math.floor(Date.UTC(2020, 0, 1) / 1000);
  const expiredMs = Date.UTC(2020, 0, 1);

  for (const exp of [expiredSeconds, expiredMs]) {
    const result = PixURL.parseHash(
      encodePayload({ ...VALID_PAYLOAD, exp }),
      { now: Date.UTC(2021, 0, 1) }
    );

    assert.equal(result.ok, false);
    assert.equal(result.reason, 'expired');
    assert.match(result.error, /expirou/i);
    assert.equal(result.expiresAt, expiredMs);
  }

  const exact = PixURL.parseHash(
    encodePayload({ ...VALID_PAYLOAD, exp: 1609459200 }),
    { now: 1609459200000 }
  );

  assert.equal(exact.ok, false);
  assert.equal(exact.reason, 'expired');
});

test('rejeita validade ambígua ou inválida', () => {
  for (const exp of [60, '60', 'amanhã', -1, true, {}]) {
    const result = PixURL.parseHash(encodePayload({ ...VALID_PAYLOAD, exp }));
    assert.equal(result.ok, false, `exp deveria falhar: ${String(exp)}`);
    assert.equal(result.reason, 'invalid');
    assert.equal(result.field, 'exp');
  }
});

test('rejeita exp fora do intervalo de Date e validade explicitamente vazia', () => {
  const invalidExpirations = [1e100, 8.64e15 + 1, '', '   ', '1e100'];

  for (const exp of invalidExpirations) {
    const result = PixURL.parseHash(encodePayload({ ...VALID_PAYLOAD, exp }));

    assert.equal(result.ok, false, `exp deveria falhar: ${String(exp)}`);
    assert.equal(result.reason, 'invalid');
    assert.equal(result.field, 'exp');
  }

  const nullExp = PixURL.parseHash(
    encodePayload({ ...VALID_PAYLOAD, exp: null })
  );

  assert.equal(nullExp.ok, true);
  assert.equal(nullExp.data.exp, null);
});

test('sanitiza tentativa de XSS no nome e cidade', () => {
  const result = PixURL.parseHash(
    encodePayload({
      k: 'pix@exemplo.com',
      n: '<script>alert("xss")</script>Maria',
      c: '<img src=x onerror=alert(1)>',
      v: 10
    })
  );

  assert.equal(result.ok, true);
  assert.equal(result.data.n, 'scriptalert("xss")/scriptMaria');
  assert.equal(result.data.c, 'img src=x onerror=alert(1)');

  for (const value of [result.data.n, result.data.c]) {
    assert.doesNotMatch(value, /[<>]/);
  }
});

test('rejeita chaves Pix malformadas sem sanitizar ou truncar', () => {
  const malformedKeys = [
    'pix<>@example.com',
    'pix@exemplo.com<script>',
    'chave com espaço',
    'chave\nquebrada',
    'a'.repeat(78),
    'é'.repeat(39) // 78 bytes em UTF-8
  ];

  for (const k of malformedKeys) {
    const result = PixURL.parseHash(encodePayload({ k, n: 'Maria', v: 10 }));

    assert.equal(result.ok, false, `chave deveria falhar: ${JSON.stringify(k)}`);
    assert.equal(result.reason, 'invalid');
    assert.equal(result.field, 'k');
  }
});

test('preserva chaves Pix válidas exatamente como recebidas', () => {
  const validKeys = [
    'pix+tag@exemplo.com',
    '123e4567-e12b-12d1-a456-426655440000',
    'a'.repeat(77)
  ];

  for (const k of validKeys) {
    const result = PixURL.parseHash(encodePayload({ k, n: 'Maria', v: 10 }));

    assert.equal(result.ok, true);
    assert.equal(result.data.k, k);
  }
});

test('sanitizeText remove controles, normaliza espaços e limita tamanho', () => {
  assert.equal(PixURL.sanitizeText('  Maria\n\t Silva  '), 'Maria Silva');
  assert.equal(PixURL.sanitizeText('<b>Oi</b>'), 'bOi/b');
  assert.equal(PixURL.sanitizeText('a'.repeat(80), 60).length, 60);
  assert.equal(PixURL.sanitizeText(null), '');
});

test('rejeita campos obrigatórios ausentes ou vazios', () => {
  const cases = [
    [{ n: 'Maria', v: 10 }, 'k'],
    [{ k: '   ', n: 'Maria', v: 10 }, 'k'],
    [{ k: 'pix@exemplo.com', v: 10 }, 'n'],
    [{ k: 'pix@exemplo.com', n: '<>', v: 10 }, 'n'],
    [{ k: 'pix@exemplo.com', n: 'Maria' }, 'v'],
    [{ k: 'pix@exemplo.com', n: 'Maria', v: '' }, 'v']
  ];

  for (const [payload, field] of cases) {
    const result = PixURL.parseHash(encodePayload(payload));
    assert.equal(result.ok, false);
    assert.equal(result.field, field);
    assert.ok(['missing', 'invalid'].includes(result.reason));
  }
});

test('valida tipos de k, n, c e v antes de qualquer coerção', () => {
  const cases = [
    [{ k: { toString: false }, n: 'Maria', v: 10 }, 'k'],
    [{ k: ['pix@exemplo.com'], n: 'Maria', v: 10 }, 'k'],
    [{ k: 'pix@exemplo.com', n: { toString: false }, v: 10 }, 'n'],
    [{ k: 'pix@exemplo.com', n: 123, v: 10 }, 'n'],
    [{ k: 'pix@exemplo.com', n: 'Maria', c: { toString: false }, v: 10 }, 'c'],
    [{ k: 'pix@exemplo.com', n: 'Maria', c: 123, v: 10 }, 'c'],
    [{ k: 'pix@exemplo.com', n: 'Maria', v: { toString: false } }, 'v']
  ];

  for (const [payload, field] of cases) {
    let result;

    assert.doesNotThrow(() => {
      result = PixURL.parseHash(encodePayload(payload));
    });

    assert.equal(result.ok, false);
    assert.equal(result.reason, 'invalid');
    assert.equal(result.field, field);
  }

  const nullCity = PixURL.parseHash(
    encodePayload({ k: 'pix@exemplo.com', n: 'Maria', c: null, v: 10 })
  );

  assert.equal(nullCity.ok, true);
  assert.equal(nullCity.data.c, '');
});

test('valida e normaliza o valor monetário', () => {
  assert.equal(PixURL.parseHash(encodePayload({ k: 'k', n: 'A', v: 150.5 })).data.v, 150.5);
  assert.equal(PixURL.parseHash(encodePayload({ k: 'k', n: 'A', v: '150,50' })).data.v, 150.5);
  assert.equal(PixURL.parseHash(encodePayload({ k: 'k', n: 'A', v: '150.50' })).data.v, 150.5);
  assert.equal(PixURL.parseHash(encodePayload({ k: 'k', n: 'A', v: 'R$ 10,00' })).data.v, 10);
  assert.equal(PixURL.parseHash(encodePayload({ k: 'k', n: 'A', v: 9999999999.99 })).data.v, 9999999999.99);
});

test('rejeita valores zerados, negativos, não numéricos ou acima do limite', () => {
  for (const v of [0, -1, 'abc', 0.001, 1e11, true]) {
    const result = PixURL.parseHash(encodePayload({ k: 'k', n: 'A', v }));
    assert.equal(result.ok, false, `valor deveria falhar: ${String(v)}`);
    assert.equal(result.reason, 'invalid');
    assert.equal(result.field, 'v');
  }
});

test('decodifica UTF-8 corretamente (acentos e emoji)', () => {
  const text = 'São Paulo 😀 coração';
  const encoded = toBase64Url(text);

  assert.equal(PixURL.decodeBase64Url(encoded), text);

  const result = PixURL.parseHash(
    encodePayload({ k: 'chave', n: 'João 😀', c: 'Brasília', v: 1 })
  );

  assert.equal(result.ok, true);
  assert.equal(result.data.n, 'João 😀');
  assert.equal(result.data.c, 'Brasília');
});

test('decodeBase64Url tolera padding e rejeita entradas inválidas', () => {
  assert.equal(PixURL.decodeBase64Url('SGVsbG8='), 'Hello');
  assert.throws(() => PixURL.decodeBase64Url('%%%%'), /inválido/i);
  assert.throws(() => PixURL.decodeBase64Url('A'), /inválido/i);
  assert.throws(() => PixURL.decodeBase64Url('QR=='), /inválido/i);
  assert.throws(() => PixURL.decodeBase64Url(''), /inválido/i);
});
