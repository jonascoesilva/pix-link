/*
 * url-parser.js
 * Leitor e validador do hash `#p=<BASE64URL>` dos links de cobrança Pix.
 *
 * Puro JavaScript (sem dependências), funciona no browser e no Node.js.
 *
 * Formato esperado do payload (JSON em Base64URL sem padding):
 *   { "k": chave, "n": nome, "c": cidade, "v": valor, "exp": validade }
 *
 * - k:   chave Pix (obrigatória, max 77 bytes, preservada sem sanitização).
 * - n:   nome do recebedor (obrigatório, max 60 caracteres).
 * - c:   cidade do recebedor (opcional, max 40 caracteres).
 * - v:   valor em reais (obrigatório, número > 0, max 9999999999.99).
 * - exp: instante de expiração (opcional): epoch em segundos, epoch em
 *        milissegundos ou string ISO 8601. O app Android deve converter a
 *        validade escolhida (ex.: 15 min) em um instante absoluto no momento
 *        de gerar o link — um valor pequeno (ex.: 60) é rejeitado por ser
 *        ambíguo.
 *
 * Uso:
 *   var result = PixURL.parseHash(window.location.hash);
 *   if (result.ok) {
 *     var data = result.data; // { k, n, c, v, exp }
 *   } else {
 *     mostrarErro(result.error); // result.reason: missing|corrupted|invalid|expired
 *   }
 */
(function (root, factory) {
  'use strict';

  if (typeof module === 'object' && module.exports) {
    module.exports = factory();
  } else {
    root.PixURL = factory();
  }
})(typeof globalThis !== 'undefined' ? globalThis : this, function () {
  'use strict';

  var MAX_KEY = 77; // bytes UTF-8
  var MAX_NAME = 60;
  var MAX_CITY = 40;
  var MAX_AMOUNT = 9999999999.99; // limite de 13 caracteres no campo 54 do EMV
  var MAX_DATE_MS = 8.64e15; // maior timestamp válido em JavaScript (Date)

  // Remove caracteres de controle e os delimitadores de tag HTML. As strings
  // resultantes são seguras para `textContent` e para qualquer interpolação
  // que escape o restante.
  var CONTROL_CHARS = /[\u0000-\u001F\u007F-\u009F]/g;
  var HTML_DELIMITERS = /[<>]/g;
  var WHITESPACE = /\s+/g;

  // Uma chave Pix é preservada como recebida: qualquer caractere de controle,
  // espaço ou delimitador HTML a torna malformada em vez de ser sanitizado.
  var INVALID_KEY_CHAR = /[\u0000-\u001F\u007F-\u009F<>\s]/;

  var strictUtf8Decoder = new TextDecoder('utf-8', {
    fatal: true,
    ignoreBOM: true
  });

  /**
   * Sanitiza um texto vindo do link: remove caracteres de controle e `<`/`>`,
   * normaliza espaços e trunca em `maxLength`.
   * @param {*} value
   * @param {number} [maxLength]
   * @returns {string}
   */
  function sanitizeText(value, maxLength) {
    if (value === null || value === undefined) return '';

    var text = String(value)
      .replace(CONTROL_CHARS, '')
      .replace(HTML_DELIMITERS, '')
      .replace(WHITESPACE, ' ')
      .trim();

    if (maxLength && text.length > maxLength) {
      text = text.slice(0, maxLength).trim();
    }

    return text;
  }

  /**
   * Mede uma string em bytes UTF-8.
   * @param {string} text
   * @returns {number}
   */
  function utf8ByteLength(text) {
    return new TextEncoder().encode(text).length;
  }

  /**
   * Valida uma chave Pix sem alterá-la. Chaves acima de 77 bytes ou com
   * caracteres de controle/espaços/`<`/`>` são rejeitadas.
   * @param {*} key
   * @returns {boolean}
   */
  function isValidPixKey(key) {
    return (
      typeof key === 'string' &&
      key.length > 0 &&
      !INVALID_KEY_CHAR.test(key) &&
      utf8ByteLength(key) <= MAX_KEY
    );
  }

  /**
   * Decodifica Base64URL (tolera padding) em bytes usando as APIs nativas.
   * @param {string} input
   * @returns {number[]}
   */
  function base64UrlToBytes(input) {
    if (typeof input !== 'string') {
      throw new Error('Base64URL inválido.');
    }

    var str = input.trim();

    if (!/^[A-Za-z0-9_-]+={0,2}$/.test(str)) {
      throw new Error('Base64URL inválido.');
    }

    var unpadded = str.replace(/=+$/, '');

    // Um resto 1 é impossível em Base64.
    if (unpadded.length % 4 === 1) {
      throw new Error('Base64URL inválido.');
    }

    var padded = unpadded.replace(/-/g, '+').replace(/_/g, '/');

    while (padded.length % 4 !== 0) {
      padded += '=';
    }

    var binary;

    try {
      binary = atob(padded);
    } catch (err) {
      throw new Error('Base64URL inválido.');
    }

    var bytes = [];

    for (var i = 0; i < binary.length; i++) {
      bytes.push(binary.charCodeAt(i));
    }

    // `atob` ignora bits de preenchimento não zero; compare com a codificação
    // canônica para rejeitar conteúdo corrompido.
    var canonical = btoa(binary)
      .replace(/\+/g, '-')
      .replace(/\//g, '_')
      .replace(/=+$/, '');

    if (canonical !== unpadded) {
      throw new Error('Base64URL inválido.');
    }

    return bytes;
  }

  /**
   * Decodifica bytes UTF-8 com validação estrita usando a API nativa.
   * @param {number[]} bytes
   * @returns {string}
   */
  function bytesToUtf8(bytes) {
    try {
      return strictUtf8Decoder.decode(new Uint8Array(bytes));
    } catch (err) {
      throw new Error('Sequência UTF-8 inválida.');
    }
  }

  /**
   * Decodifica uma string Base64URL em texto UTF-8.
   * @param {string} input
   * @returns {string}
   */
  function decodeBase64Url(input) {
    return bytesToUtf8(base64UrlToBytes(input));
  }

  /**
   * Extrai o valor de `p` do hash (`#p=...`), aceitando parâmetros extras.
   * @param {*} hash
   * @returns {string}
   */
  function extractEncoded(hash) {
    var raw = hash === null || hash === undefined ? '' : String(hash);

    if (raw.charAt(0) === '#') {
      raw = raw.slice(1);
    }

    var parts = raw.split('&');

    for (var i = 0; i < parts.length; i++) {
      var part = parts[i];
      var separator = part.indexOf('=');

      if (separator === -1) continue;

      if (part.slice(0, separator) === 'p') {
        var value = part.slice(separator + 1);

        if (value === '') {
          throw new Error('Parâmetro "p" vazio.');
        }

        return value;
      }
    }

    throw new Error('Parâmetro "p" ausente.');
  }

  /**
   * Valida e normaliza o valor monetário para número com duas casas decimais.
   * @param {*} value
   * @returns {number}
   */
  function parseAmount(value) {
    var raw;

    if (typeof value === 'number') {
      raw = String(value);
    } else if (typeof value === 'string') {
      raw = value.trim().replace(/^R\$\s*/i, '');
    } else {
      throw new Error('valor inválido.');
    }

    // Aceita apenas inteiro ou decimal com 1-2 casas, sem notação científica,
    // sinais ou separadores de milhares (o link não precisa deles).
    if (!/^[0-9]+([.,][0-9]{1,2})?$/.test(raw)) {
      throw new Error('valor inválido.');
    }

    var amount = Number(raw.replace(',', '.'));

    if (!isFinite(amount) || amount <= 0) {
      throw new Error('valor inválido.');
    }
    if (amount > MAX_AMOUNT) {
      throw new Error('valor acima do limite permitido.');
    }

    return Math.round(amount * 100) / 100;
  }

  /**
   * Converte epoch em segundos/milissegundos para milissegundos.
   * @param {number} value
   * @returns {number}
   */
  function numericTimestamp(value) {
    if (!isFinite(value) || value <= 0) {
      throw new Error('validade do link inválida.');
    }

    var timestamp;

    if (value >= 1e12) {
      timestamp = Math.round(value);
    } else if (value >= 1e9) {
      timestamp = Math.round(value * 1000);
    } else {
      // Valores pequenos seriam ambíguos (duração em minutos? epoch de 1970?).
      throw new Error('validade do link inválida.');
    }

    if (timestamp <= 0 || timestamp > MAX_DATE_MS) {
      throw new Error('validade do link inválida.');
    }

    return timestamp;
  }

  /**
   * Interpreta o campo `exp`. Retorna `null` quando ausente.
   * @param {*} exp
   * @returns {number|null} timestamp em milissegundos
   */
  function parseExpiration(exp) {
    if (exp === null || exp === undefined) return null;

    if (typeof exp === 'number') {
      return numericTimestamp(exp);
    }

    if (typeof exp === 'string') {
      var text = exp.trim();

      if (text === '') {
        throw new Error('validade do link inválida.');
      }

      if (/^[0-9]+$/.test(text) || /^[0-9]+\.[0-9]+$/.test(text)) {
        return numericTimestamp(Number(text));
      }

      var parsed = Date.parse(text);

      if (!isFinite(parsed) || Math.abs(parsed) > MAX_DATE_MS) {
        throw new Error('validade do link inválida.');
      }

      return parsed;
    }

    throw new Error('validade do link inválida.');
  }

  /**
   * Resolve o instante atual para comparação de expiração.
   * @param {number|Date} [now]
   * @returns {number}
   */
  function resolveNow(now) {
    if (now === undefined || now === null) {
      return Date.now();
    }
    if (now instanceof Date) {
      return now.getTime();
    }
    if (typeof now === 'number' && isFinite(now)) {
      return now;
    }

    throw new TypeError('options.now deve ser um número (ms) ou um Date.');
  }

  /**
   * Monta um resultado de erro.
   * @param {string} message
   * @param {string} reason
   * @param {string} [field]
   * @returns {Object}
   */
  function failure(message, reason, field) {
    var result = { ok: false, error: message, reason: reason };

    if (field) {
      result.field = field;
    }

    return result;
  }

  /**
   * Lê e valida o hash `#p=<BASE64URL>`.
   *
   * @param {string} [hash] Hash da URL. Quando omitido, usa
   *   `window.location.hash` (no browser).
   * @param {Object} [options]
   * @param {number|Date} [options.now] Instante usado para checar `exp`
   *   (facilita testes determinísticos).
   * @returns {{ok: true, data: {k: string, n: string, c: string, v: number, exp: number|null}}|
   *           {ok: false, error: string, reason: string, field?: string, expiresAt?: number}}
   */
  function parseHash(hash, options) {
    var rawHash = hash;

    if (rawHash === undefined || rawHash === null) {
      rawHash = typeof window !== 'undefined' && window.location
        ? window.location.hash
        : '';
    }

    options = options || {};

    var encoded;

    try {
      encoded = extractEncoded(rawHash);
    } catch (err) {
      return failure('Link inválido: parâmetro "p" ausente na URL.', 'missing');
    }

    var json;

    try {
      json = decodeBase64Url(encoded);
    } catch (err) {
      return failure(
        'Link inválido: não foi possível ler os dados da cobrança.',
        'corrupted'
      );
    }

    var payload;

    try {
      payload = JSON.parse(json);
    } catch (err) {
      return failure(
        'Link inválido: não foi possível ler os dados da cobrança.',
        'corrupted'
      );
    }

    if (!payload || typeof payload !== 'object' || Array.isArray(payload)) {
      return failure('Link inválido: dados da cobrança ausentes.', 'corrupted');
    }

    if (payload.k === undefined || payload.k === null) {
      return failure('Link inválido: chave Pix ausente.', 'missing', 'k');
    }

    if (typeof payload.k !== 'string') {
      return failure('Link inválido: chave Pix inválida.', 'invalid', 'k');
    }

    if (payload.k.trim() === '') {
      return failure('Link inválido: chave Pix ausente.', 'missing', 'k');
    }

    if (!isValidPixKey(payload.k)) {
      return failure('Link inválido: chave Pix inválida.', 'invalid', 'k');
    }

    // A chave é preservada exatamente como recebida (sem sanitização).
    var key = payload.k;

    if (payload.n === undefined || payload.n === null) {
      return failure('Link inválido: nome do recebedor ausente.', 'missing', 'n');
    }

    if (typeof payload.n !== 'string') {
      return failure('Link inválido: nome do recebedor inválido.', 'invalid', 'n');
    }

    var name = sanitizeText(payload.n, MAX_NAME);

    if (name === '') {
      return failure('Link inválido: nome do recebedor inválido.', 'invalid', 'n');
    }

    var city = '';

    if (payload.c !== undefined && payload.c !== null) {
      if (typeof payload.c !== 'string') {
        return failure('Link inválido: cidade do recebedor inválida.', 'invalid', 'c');
      }

      city = sanitizeText(payload.c, MAX_CITY);
    }

    if (payload.v === undefined || payload.v === null) {
      return failure('Link inválido: valor ausente.', 'missing', 'v');
    }

    var amount;

    try {
      amount = parseAmount(payload.v);
    } catch (err) {
      return failure('Link inválido: ' + err.message, 'invalid', 'v');
    }

    var expiration;

    try {
      expiration = parseExpiration(payload.exp);
    } catch (err) {
      return failure('Link inválido: ' + err.message, 'invalid', 'exp');
    }

    var now = resolveNow(options.now);

    if (expiration !== null && expiration <= now) {
      return {
        ok: false,
        error: 'Este link Pix expirou.',
        reason: 'expired',
        expiresAt: expiration
      };
    }

    return {
      ok: true,
      data: {
        k: key,
        n: name,
        c: city,
        v: amount,
        exp: expiration
      }
    };
  }

  return {
    parseHash: parseHash,
    decodeBase64Url: decodeBase64Url,
    sanitizeText: sanitizeText,
    parseExpiration: parseExpiration
  };
});
