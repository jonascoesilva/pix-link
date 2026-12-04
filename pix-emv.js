/*
 * pix-emv.js
 * Gerador de payload BR Code (EMV® QRCPS-MPM) do Banco Central do Brasil.
 *
 * Puro JavaScript (sem dependências), funciona no browser e no Node.js.
 *
 * Uso:
 *   const { buildPayload } = PixEMV;
 *   const code = buildPayload({ chave, nome, cidade, valor, txid });
 */
(function (root, factory) {
  'use strict';

  if (typeof module === 'object' && module.exports) {
    module.exports = factory();
  } else {
    root.PixEMV = factory();
  }
})(typeof globalThis !== 'undefined' ? globalThis : this, function () {
  'use strict';

  var GUI = 'br.gov.bcb.pix';
  var DEFAULT_TXID = '***';
  var MAX_NAME = 25;
  var MAX_CITY = 15;
  var MAX_KEY = 77;
  var MAX_TXID = 25;

  // Caracteres permitidos em nome/cidade (já sem acentos): A-Z, 0-9,
  // espaço e pontuação simples. Qualquer outro caractere é removido.
  var INVALID_TEXT_CHARS = /[^A-Z0-9 .,'&()\/-]/g;
  var COMBINING_MARKS = /[\u0300-\u036f]/g;

  /**
   * Remove acentos, converte para maiúsculas, elimina caracteres inválidos,
   * normaliza espaços e trunca em `maxLength` caracteres.
   * @param {*} value
   * @param {number} maxLength
   * @returns {string}
   */
  function normalizeText(value, maxLength) {
    if (value === null || value === undefined) return '';

    var text = String(value);

    if (typeof text.normalize === 'function') {
      text = text.normalize('NFD').replace(COMBINING_MARKS, '');
    }

    text = text
      .toUpperCase()
      .replace(INVALID_TEXT_CHARS, '')
      .replace(/\s+/g, ' ')
      .trim();

    if (maxLength && text.length > maxLength) {
      text = text.slice(0, maxLength).trim();
    }

    return text;
  }

  /**
   * Formata o valor como string decimal com ponto e duas casas ("150.50").
   * Aceita number ou string, com prefixo opcional "R$", ponto como decimal
   * ("1234.56") ou vírgula como decimal com milhares agrupados ("1.234,56",
   * "1,234.56"). Retorna '' para valores ausentes/zerados/vazios (campo 54
   * opcional). Lança erro se o valor for explicitamente informado mas inválido.
   * @param {number|string|null|undefined} value
   * @returns {string}
   */
  function formatAmount(value) {
    if (value === null || value === undefined) return '';

    var rawStr = String(value).trim();
    if (rawStr === '') return '';

    // Prefixo opcional "R$" (com ou sem espaço depois).
    if (/^R\$/i.test(rawStr)) {
      rawStr = rawStr.replace(/^R\$\s*/i, '');
      if (rawStr === '') {
        throw new Error('Valor inválido: formato numérico inválido.');
      }
    }

    if (/[eE]/.test(rawStr)) {
      throw new Error('Valor inválido: notação científica não permitida.');
    }

    // Valida a string inteira: apenas dígitos e separadores. Isso rejeita
    // sinais, espaços internos, letras e qualquer outro caractere.
    if (!/^[0-9.,]+$/.test(rawStr)) {
      throw new Error('Valor inválido: formato numérico inválido.');
    }

    var lastDot = rawStr.lastIndexOf('.');
    var lastComma = rawStr.lastIndexOf(',');
    var decimalSep = '';
    var thousandsSep = '';

    if (lastDot !== -1 && lastComma !== -1) {
      // O separador que aparece por último é o decimal; o outro é de milhares.
      if (lastDot > lastComma) {
        decimalSep = '.';
        thousandsSep = ',';
      } else {
        decimalSep = ',';
        thousandsSep = '.';
      }
    } else if (lastComma !== -1) {
      decimalSep = ',';
    } else if (lastDot !== -1) {
      decimalSep = '.';
    }

    var integerPart = rawStr;
    var fractionPart = '';

    if (decimalSep !== '') {
      var decimalIndex = rawStr.lastIndexOf(decimalSep);
      integerPart = rawStr.slice(0, decimalIndex);
      fractionPart = rawStr.slice(decimalIndex + 1);

      if (integerPart === '' || fractionPart === '') {
        throw new Error('Valor inválido: formato numérico inválido.');
      }
      if (!/^[0-9]+$/.test(fractionPart)) {
        throw new Error('Valor inválido: formato numérico inválido.');
      }
      if (fractionPart.length > 2) {
        throw new Error('Valor inválido: no máximo 2 casas decimais.');
      }
    }

    // Valida o agrupamento de milhares antes de removê-lo.
    if (thousandsSep !== '') {
      var groups = integerPart.split(thousandsSep);

      if (groups.length < 2 || !/^[0-9]{1,3}$/.test(groups[0])) {
        throw new Error('Valor inválido: agrupamento de milhares inválido.');
      }
      for (var g = 1; g < groups.length; g++) {
        if (!/^[0-9]{3}$/.test(groups[g])) {
          throw new Error('Valor inválido: agrupamento de milhares inválido.');
        }
      }
    } else if (!/^[0-9]+$/.test(integerPart)) {
      throw new Error('Valor inválido: formato numérico inválido.');
    }

    var integerDigits = thousandsSep === ''
      ? integerPart
      : integerPart.split(thousandsSep).join('');

    // Remove zeros à esquerda, mantendo ao menos um dígito.
    integerDigits = integerDigits.replace(/^0+(?=\d)/, '');

    fractionPart = (fractionPart + '00').slice(0, 2);

    // Zero exato: campo 54 omitido (Pix sem valor definido).
    if (integerDigits === '0' && fractionPart === '00') {
      return '';
    }

    var formatted = integerDigits + '.' + fractionPart;

    if (formatted.length > 13) {
      throw new Error('Valor inválido: excede o limite do campo 54 (13 caracteres).');
    }

    return formatted;
  }

  /**
   * Normaliza o txid (reference label): apenas alfanuméricos, max 25.
   * Quando ausente, usa o padrão "***".
   * @param {*} value
   * @returns {string}
   */
  function normalizeTxid(value) {
    if (value === null || value === undefined) return DEFAULT_TXID;

    var txid = String(value);
    if (typeof txid.normalize === 'function') {
      txid = txid.normalize('NFD').replace(COMBINING_MARKS, '');
    }

    txid = txid.replace(/[^A-Za-z0-9]/g, '').slice(0, MAX_TXID);

    return txid === '' ? DEFAULT_TXID : txid;
  }

  /**
   * Codifica uma string em bytes UTF-8.
   * @param {string} str
   * @returns {number[]}
   */
  function toUtf8Bytes(str) {
    if (typeof TextEncoder !== 'undefined') {
      return Array.prototype.slice.call(new TextEncoder().encode(str));
    }

    var bytes = [];
    for (var i = 0; i < str.length; i++) {
      var code = str.charCodeAt(i);

      if (code < 0x80) {
        bytes.push(code);
      } else if (code < 0x800) {
        bytes.push(0xc0 | (code >> 6), 0x80 | (code & 0x3f));
      } else if (code >= 0xd800 && code <= 0xdbff) {
        var next = str.charCodeAt(++i);
        var codePoint = 0x10000 + ((code - 0xd800) << 10) + (next - 0xdc00);
        bytes.push(
          0xf0 | (codePoint >> 18),
          0x80 | ((codePoint >> 12) & 0x3f),
          0x80 | ((codePoint >> 6) & 0x3f),
          0x80 | (codePoint & 0x3f)
        );
      } else {
        bytes.push(
          0xe0 | (code >> 12),
          0x80 | ((code >> 6) & 0x3f),
          0x80 | (code & 0x3f)
        );
      }
    }

    return bytes;
  }

  /**
   * Quantidade de bytes UTF-8 de uma string.
   * @param {string} str
   * @returns {number}
   */
  function utf8Length(str) {
    return toUtf8Bytes(String(str)).length;
  }

  /**
   * Monta um campo TLV (tag + tamanho com 2 dígitos + valor).
   * @param {string} id
   * @param {*} value
   * @returns {string}
   */
  function tlv(id, value) {
    var str = value === null || value === undefined ? '' : String(value);
    var length = utf8Length(str);

    if (length > 99) {
      throw new Error('Campo "' + id + '" excede o limite de 99 caracteres.');
    }

    return String(id) + (length < 10 ? '0' + length : String(length)) + str;
  }

  /**
   * Calcula o CRC16-CCITT (polinômio 0x1021, init 0xFFFF, sem reflexão)
   * e retorna 4 caracteres hexadecimais maiúsculos.
   * @param {string} payload
   * @returns {string}
   */
  function crc16(payload) {
    var bytes = toUtf8Bytes(String(payload));
    var crc = 0xffff;

    for (var i = 0; i < bytes.length; i++) {
      crc ^= bytes[i] << 8;

      for (var bit = 0; bit < 8; bit++) {
        if (crc & 0x8000) {
          crc = ((crc << 1) ^ 0x1021) & 0xffff;
        } else {
          crc = (crc << 1) & 0xffff;
        }
      }
    }

    return ('000' + crc.toString(16).toUpperCase()).slice(-4);
  }

  /**
   * Gera o payload completo do BR Code (Pix Copia e Cola).
   *
   * @param {Object} data
   * @param {string} data.chave   Chave Pix (obrigatória).
   * @param {string} data.nome    Nome do recebedor (obrigatório, max 25).
   * @param {string} data.cidade  Cidade do recebedor (obrigatória, max 15).
   * @param {number|string} [data.valor] Valor (opcional, 2 casas decimais).
   * @param {string} [data.txid]  Identificador (opcional, padrão "***").
   * @returns {string} BR Code com CRC16 válido.
   */
  function buildPayload(data) {
    if (!data || typeof data !== 'object') {
      throw new TypeError('buildPayload espera um objeto com os dados da cobrança.');
    }

    var chave = data.chave === null || data.chave === undefined ? '' : String(data.chave).trim();
    if (chave === '') {
      throw new Error('A chave Pix é obrigatória.');
    }
    if (utf8Length(chave) > MAX_KEY) {
      throw new Error('A chave Pix excede o limite de ' + MAX_KEY + ' caracteres.');
    }

    var nome = normalizeText(data.nome, MAX_NAME);
    if (nome === '') {
      throw new Error('O nome do recebedor é obrigatório.');
    }

    var cidade = normalizeText(data.cidade, MAX_CITY);
    if (cidade === '') {
      throw new Error('A cidade do recebedor é obrigatória.');
    }

    var valor = formatAmount(data.valor);
    var txid = normalizeTxid(data.txid);

    var merchantAccount = tlv('00', GUI) + tlv('01', chave);

    var payload =
      tlv('00', '01') +
      tlv('26', merchantAccount) +
      tlv('52', '0000') +
      tlv('53', '986');

    if (valor !== '') {
      payload += tlv('54', valor);
    }

    payload +=
      tlv('58', 'BR') +
      tlv('59', nome) +
      tlv('60', cidade) +
      tlv('62', tlv('05', txid)) +
      '6304';

    return payload + crc16(payload);
  }

  return {
    buildPayload: buildPayload,
    crc16: crc16,
    normalizeText: normalizeText,
    formatAmount: formatAmount,
    normalizeTxid: normalizeTxid,
    tlv: tlv
  };
});
