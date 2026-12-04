'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const PixEMV = require('./pix-emv.js');

/**
 * BR Code real e válido (formato oficial do Banco Central).
 * CRC 248D conferido de forma independente (CRC-16/CCITT-FALSE,
 * polinômio 0x1021, init 0xFFFF).
 */
const REAL_BR_CODE =
  '00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-b231-123e456789ab' +
  '5204000053039865406100.005802BR5913FULANO DE TAL6008BRASILIA' +
  '62070503***6304248D';

/**
 * Exemplo oficial da seção 2.6.3 do Manual de Padrões para Iniciação do Pix.
 * O CRC 1D3D corresponde ao payload sem os 4 caracteres finais.
 */
const BCB_EXAMPLE =
  '00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-a456-426655440000' +
  '5204000053039865802BR5913Fulano de Tal6008BRASILIA62070503***63041D3D';

/** Variante explícita: mesma chave, nome normalizado e campo 54 = 150.50. */
const BCB_EXAMPLE_VARIANT =
  '00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-a456-426655440000' +
  '5204000053039865406150.505802BR5913FULANO DE TAL6008BRASILIA' +
  '62070503***63043950';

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

test('CRC16-CCITT (0x1021, init 0xFFFF) bate com o vetor conhecido', () => {
  // Vetor oficial "123456789" -> 0x29B1 para CRC-16/CCITT-FALSE.
  assert.equal(PixEMV.crc16('123456789'), '29B1');
});

test('gera exatamente um BR Code real válido e com CRC correto', () => {
  const payload = PixEMV.buildPayload({
    chave: '123e4567-e12b-12d1-b231-123e456789ab',
    nome: 'Fulano de Tal',
    cidade: 'Brasília',
    valor: '100,00',
    txid: ''
  });

  assert.equal(payload, REAL_BR_CODE);
  assert.equal(PixEMV.crc16(payload.slice(0, -4)), payload.slice(-4));
});

test('CRC16 bate com o exemplo oficial da seção 2.6.3 do Banco Central', () => {
  assert.equal(BCB_EXAMPLE.slice(-4), '1D3D');
  assert.equal(PixEMV.crc16(BCB_EXAMPLE.slice(0, -4)), '1D3D');
});

test('gera exatamente a variante explícita do exemplo oficial (150.50)', () => {
  const payload = PixEMV.buildPayload({
    chave: '123e4567-e12b-12d1-a456-426655440000',
    nome: 'Fulano de Tal',
    cidade: 'Brasília',
    valor: '150,50',
    txid: ''
  });

  assert.equal(payload, BCB_EXAMPLE_VARIANT);
  assert.equal(payload.slice(-4), '3950');
  assert.equal(PixEMV.crc16(payload.slice(0, -4)), '3950');
});

test('payload contém todos os campos TLV obrigatórios na ordem correta', () => {
  const payload = PixEMV.buildPayload({
    chave: '123e4567-e12b-12d1-b231-123e456789ab',
    nome: 'Fulano de Tal',
    cidade: 'Brasília',
    valor: '100,00'
  });

  assert.ok(payload.startsWith('000201'));
  assert.deepEqual(
    [...parseTlv(payload).keys()],
    ['00', '26', '52', '53', '54', '58', '59', '60', '62', '63']
  );

  const fields = parseTlv(payload);
  assert.equal(fields.get('00'), '01');
  assert.equal(fields.get('52'), '0000');
  assert.equal(fields.get('53'), '986');
  assert.equal(fields.get('54'), '100.00');
  assert.equal(fields.get('58'), 'BR');
  assert.equal(fields.get('59'), 'FULANO DE TAL');
  assert.equal(fields.get('60'), 'BRASILIA');
  assert.equal(fields.get('62'), '0503***');

  const merchant = parseTlv(fields.get('26'));
  assert.equal(merchant.get('00'), 'br.gov.bcb.pix');
  assert.equal(merchant.get('01'), '123e4567-e12b-12d1-b231-123e456789ab');
});

test('normaliza nome (acentos, maiúsculas, inválidos, limite 25)', () => {
  assert.equal(PixEMV.normalizeText('José Ção', 25), 'JOSE CAO');
  assert.equal(PixEMV.normalizeText('  ana   maria  ', 25), 'ANA MARIA');
  assert.equal(PixEMV.normalizeText('a'.repeat(40), 25).length, 25);
  assert.equal(PixEMV.normalizeText('Loja @#$ 123', 25), 'LOJA 123');
});

test('normaliza cidade com limite de 15 caracteres', () => {
  assert.equal(PixEMV.normalizeText('São Paulo', 15), 'SAO PAULO');
  assert.equal(PixEMV.normalizeText('Rio de Janeiro', 15), 'RIO DE JANEIRO');
  assert.equal(PixEMV.normalizeText('São José do Rio Preto', 15), 'SAO JOSE DO RIO');
  assert.equal(PixEMV.normalizeText('a'.repeat(30), 15).length, 15);
});

test('formata o valor com duas casas decimais e ponto', () => {
  assert.equal(PixEMV.formatAmount(150.5), '150.50');
  assert.equal(PixEMV.formatAmount('150,5'), '150.50');
  assert.equal(PixEMV.formatAmount('1.234,56'), '1234.56');
  assert.equal(PixEMV.formatAmount('R$ 10,00'), '10.00');
  assert.equal(PixEMV.formatAmount(''), '');
  assert.equal(PixEMV.formatAmount(null), '');
  assert.equal(PixEMV.formatAmount(undefined), '');
});

test('formatAmount valida a string completa sem alterar valores inválidos', () => {
  assert.throws(() => PixEMV.formatAmount(1e21), /inválid|excede|notação/i);
  assert.throws(() => PixEMV.formatAmount('abc15'), /inválid/i);
  assert.throws(() => PixEMV.formatAmount(0.001), /inválid/i);
  assert.throws(() => PixEMV.formatAmount('0,001'), /inválid/i);
  assert.throws(() => PixEMV.formatAmount(10000000000), /inválid|excede/i);
  assert.throws(() => PixEMV.formatAmount('1 5'), /inválid/i);
  assert.throws(() => PixEMV.formatAmount('1..2,3'), /inválid/i);
});

test('aceita prefixo R$, zero exato e agrupamentos válidos', () => {
  assert.equal(PixEMV.formatAmount('R$10,00'), '10.00');
  assert.equal(PixEMV.formatAmount('R$ 0,00'), '');
  assert.equal(PixEMV.formatAmount('0,00'), '');
  assert.equal(PixEMV.formatAmount('0'), '');
  assert.equal(PixEMV.formatAmount('1,234.56'), '1234.56');
  assert.equal(PixEMV.formatAmount('12.345.678,90'), '12345678.90');
  assert.equal(PixEMV.formatAmount('1234,56'), '1234.56');
  assert.equal(PixEMV.formatAmount('1234.56'), '1234.56');
});

test('valor vazio/zero omite o campo 54 (Pix sem valor definido)', () => {
  assert.equal(PixEMV.formatAmount(0), '');
  assert.equal(PixEMV.formatAmount('0'), '');
  assert.equal(PixEMV.formatAmount('0,00'), '');
  const payload = PixEMV.buildPayload({
    chave: 'pix@email.br',
    nome: 'Maria',
    cidade: 'Rio'
  });
  const fields = parseTlv(payload);
  assert.equal(fields.has('54'), false);
  assert.equal(PixEMV.crc16(payload.slice(0, -4)), payload.slice(-4));
});

test('txid: padrão "***", remove inválidos e limita a 25 caracteres', () => {
  assert.equal(PixEMV.normalizeTxid(''), '***');
  assert.equal(PixEMV.normalizeTxid(undefined), '***');
  assert.equal(PixEMV.normalizeTxid('pedido-123'), 'pedido123');
  assert.equal(PixEMV.normalizeTxid('x'.repeat(40)).length, 25);

  const payload = PixEMV.buildPayload({
    chave: 'pix@email.br',
    nome: 'Maria',
    cidade: 'Rio',
    valor: '10,00',
    txid: 'pedido-123'
  });

  assert.equal(parseTlv(payload).get('62'), '0509pedido123');
  assert.equal(PixEMV.crc16(payload.slice(0, -4)), payload.slice(-4));
});

test('preserva a chave Pix exatamente como informada', () => {
  const payload = PixEMV.buildPayload({
    chave: '+5511999999999',
    nome: 'José Ção',
    cidade: 'São Paulo',
    valor: 150.5,
    txid: 'pedido-123'
  });

  const merchant = parseTlv(parseTlv(payload).get('26'));
  assert.equal(merchant.get('01'), '+5511999999999');
  assert.equal(
    payload.slice(-4),
    PixEMV.crc16(payload.slice(0, -4))
  );
});

test('rejeita dados obrigatórios ausentes', () => {
  assert.throws(() => PixEMV.buildPayload(), /objeto/i);
  assert.throws(
    () => PixEMV.buildPayload({ chave: '', nome: 'A', cidade: 'B' }),
    /chave Pix/i
  );
  assert.throws(
    () => PixEMV.buildPayload({ chave: 'k', nome: '', cidade: 'B' }),
    /nome/i
  );
  assert.throws(
    () => PixEMV.buildPayload({ chave: 'k', nome: 'A', cidade: '' }),
    /cidade/i
  );
});
