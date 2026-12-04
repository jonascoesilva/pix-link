# Relatório de QA — Fase 1

## Task 1.1 — Primeira revisão

- `node --test web/pix-emv.test.js`: 10/10 passaram.
- Reprovada na revisão de valores. `formatAmount(1e21)` devolve `121.00`, `formatAmount('abc15')` devolve `15.00`, `formatAmount(0.001)` devolve `0.00` e `formatAmount(10000000000)` devolve `10000000000.00` (14 caracteres, acima do limite 13 do campo 54). Quando houver valor explícito inválido a geração deve lançar erro em vez de alterar ou omitir a quantia. Valide a sintaxe por inteiro, preserve os formatos válidos testados e mantenha a opção sem valor quando ele estiver ausente.
- O teste dito real usa uma chave diferente da publicada no exemplo do Banco Central. Acrescente uma asserção do CRC `1D3D` do exemplo oficial da seção 2.6.3 (link abaixo). Teste também a igualdade do payload inteiro com uma variante explícita do exemplo (mesma chave, nome normalizado, campo 54 com `150.50`); CRC `3950` conferido independentemente com Python `binascii.crc_hqx`.
- Fonte: https://www.bcb.gov.br/content/estabilidadefinanceira/pix/Regulamento_Pix/II_ManualdePadroesparaIniciacaodoPix.pdf#page=14

Dados da seção 2.6.3 para os testes (sem necessidade de consulta externa):

```text
00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-a456-4266554400005204000053039865802BR5913Fulano de Tal6008BRASILIA62070503***63041D3D
00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-a456-4266554400005204000053039865406150.505802BR5913FULANO DE TAL6008BRASILIA62070503***63043950
```

## Task 1.1 — Segunda revisão

- `node --test web/pix-emv.test.js` falha porque `formatAmount('R$ 10,00')` e `formatAmount(0)` passaram a lançar erro. Preserve o prefixo opcional `R$` e a omissão do campo com zero exato no gerador conforme a suíte original. Valor positivo menor que um centavo continua inválido e deve lançar erro.
- A validação ainda altera o valor: `formatAmount('1 5')` devolve `15.00` e `formatAmount('1..2,3')` devolve `12.30`. Valide a string completa antes de tirar agrupamentos, aceitando ponto como decimal ou vírgula decimal com milhares corretamente agrupados.
- Copie os dois vetores exatos do bloco acima para os testes. A chave oficial termina em `a456-426655440000`, por isso o CRC da variante é `3950`. Não é necessário consultar a web.


## Task 1.1 — Aprovada

- Node: 14/14 testes passaram. CRC oficial `1D3D` e variante de R$ 150,50 com CRC `3950` conferidos com `binascii.crc_hqx`.
- Playwright (360 × 800): o módulo carregado no navegador gerou o payload completo da variante com `5406150.50` e `63043950`.

## Task 1.2 — Primeira revisão

- Os 29 testes passaram, mas o parser cria uma chave diferente. `k: 'pix<>@example.com'` vira `pix@example.com` e `k: 'a'.repeat(77) + 'b'` é truncada para 77 caracteres. Rejeite chaves malformadas ou acima de 77 bytes e preserve as chaves aceitas exatamente como recebidas. Não aplique a sanitização de texto visual na chave de pagamento.
- Um JSON com `n: { toString: false }` lança `TypeError: Cannot convert object to primitive value` em `parseHash`. Valide os tipos de `k`, `n` e `c` antes de qualquer coerção. Para `c`, mantenha ausência/null como cidade opcional.
- `exp: 1e100` e `exp: ''` aceitam o link. Rejeite timestamps fora do intervalo válido de `Date` e validade explicitamente vazia. Mantenha ausência/null como opcional e preserve os formatos de data válidos da suíte.
- Acrescente regressões para esses casos. Use as APIs nativas de Base64 e UTF-8 estrito se puder simplificar o código preservando o contrato e os testes.


## Task 1.2 — Aprovada

- Node passou nos 33 testes, com regressões de tipo, integridade da chave e expiração.
- Playwright (360 × 800) leu o hash da URL e confirmou a decodificação UTF-8, a rejeição do hash corrompido ou expirado, a sanitização da marcação no nome e a rejeição da chave malformada.
- O parser aceita `exp` como instante absoluto em segundos Unix, milissegundos Unix ou data em formato ISO. Campo ausente ou nulo indica link sem expiração.

## Task 1.3 — Primeira revisão

- Com `index.html#p=<dados-válidos>` aberto em 360 × 800, `Tab` foca “Ir para o conteúdo” e `Enter` troca o fragmento para `#main`. A URL perde os dados da cobrança.
- Pode remover o atalho e seu CSS, pois o `main` é o primeiro bloco e não há cabeçalho ou navegação para pular. Preserve os estilos de foco do botão. O contraste final do QR provisório é 4,91:1 e o botão tem 5,47:1.


## Task 1.3 — Aprovada

- Node passou nos 33 testes existentes.
- Playwright inspecionou o checkout e o cartão de erro em 360 × 800. Ambos couberam na janela. Em 320 × 700, o checkout manteve apenas rolagem vertical.
- O contraste medido foi de 5,47:1 no botão e 6,66:1 na área provisória do QR. Botão com 54 px de altura e área de QR de 224 × 224 px.
- `Tab` foca o botão e `Enter` preserva o fragmento `#p=`.
