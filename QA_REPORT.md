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

## Task 1.4 — Primeira revisão

- O Playwright abriu um link de R$ 150,50 e navegou na mesma aba para outro `#p=` de R$ 42,75. A URL mudou e a tela continuou mostrando R$ 150,50 e o recebedor anterior. Ao mudar o hash, revalide e atualize checkout, QR e payload copiado. Ao mudar para um hash inválido ou expirado, limpe os dados anteriores e mostre o erro. Proteja também o feedback contra resultados de cópia que retornem após a troca da cobrança.
- Com as duas APIs de cópia indisponíveis, a mensagem pede para tocar e segurar o código para copiar manualmente, mas não há código selecionável. Mostre o payload em um campo somente leitura acessível nesse caso, e limpe-o na troca de cobrança. Preserve o sucesso e a tentativa de fallback.
- `qrcode-generator.js` corresponde byte a byte ao pacote publicado 1.4.4, mas o diretório ainda não contém o texto da licença MIT. Inclua `web/vendor/LICENSE` a partir do arquivo oficial em https://raw.githubusercontent.com/kazuhikoarase/qrcode-generator/master/LICENSE e preserve a biblioteca original.
- O caminho principal já passou com QR decodificado independentemente e clipboard idêntico ao payload de R$ 150,50. Preserve esse comportamento.

## Task 1.4 — Segunda revisão

- No Playwright, a primeira chamada a `clipboard.writeText` ficou pendente para a cobrança de R$ 150,50. Na mesma aba o hash mudou para R$ 42,75, a segunda cópia passou e o clipboard continha `540542.75`. Rejeitar em seguida a primeira promessa acionou `execCommand` da cobrança antiga, sobrescrevendo o clipboard com `5406150.50`. O código atual protege o feedback depois que o fallback já escreveu.
- Verifique se o identificador da cópia ainda corresponde à cobrança atual antes de executar o fallback. Preserve o fallback quando a rejeição pertence à cobrança atual. Exercite a rejeição atrasada no teste Node existente.


## Task 1.4 — Aprovada

- Node passou nos 38 testes com `node --test web/`.
- Em 360 × 800, o Playwright abriu um link completo, exibiu recebedor e cidade com acentos e copiou o BR Code de 147 caracteres. O conteúdo começa com `000201`, contém o campo de valor `5406150.50` e termina em `63043950`. O QR exibido foi decodificado pelo ZXing e reproduziu exatamente o mesmo BR Code.
- O Playwright confirmou o fallback `execCommand`, o campo de cópia manual em caso de falha das duas APIs e a limpeza dos dados ao trocar de link. A rejeição atrasada de uma tentativa da cobrança anterior preservou o clipboard da cobrança atual.
- Links corrompidos e expirados exibiram o erro e ocultaram a ação de cópia. Links sem cidade ocultam a linha na tela e preenchem o campo 60 com `BRASIL`.
- A biblioteca local `qrcode-generator` 1.4.4 foi conferida contra o pacote npm original e acompanha a licença MIT oficial.


# Relatório de QA — Fase 2

## Task 2.1 — Aprovada

- No Windows, `./gradlew.bat testDebugUnitTest assembleDebug --console=plain` terminou com `BUILD SUCCESSFUL`. O módulo inicial ainda não contém fontes de teste, e `testDebugUnitTest` retornou `NO-SOURCE`.
- APK de debug montado com JDK 17, SDK 35, AGP 8.7.3 e wrapper Gradle 8.9. Os hashes SHA-256 da distribuição e do JAR do wrapper conferem com os publicados pelo Gradle.
- Projeto Kotlin e Compose Material 3 com `BASE_CHECKOUT_URL` definida como `https://github.io`, conforme o placeholder da tarefa. Configuração local do SDK excluída do Git.

## Task 2.2 — Primeira revisão

- `testDebugUnitTest assembleDebug` passou com 7 testes, mas o teste de interoperabilidade compara vetores fixos. O critério pede validar o resultado Kotlin usando o parser real da Fase 1. No JUnit, passe a URL recém-gerada ao Node via `ProcessBuilder`, chame `parseHash` de `web/url-parser.js` e valide campos, acentos e validade com relógio fixo. Use caminho relativo ao projeto, sem depender deste computador.
- O Android usa um codificador Base64 manual. A tarefa especifica `android.util.Base64` com `URL_SAFE or NO_WRAP or NO_PADDING`. Use a API nativa em produção e, se precisar testar em JVM pura, injete um encoder de teste baseado em `java.util.Base64`, sem adicionar Robolectric.
- A execução da classe Kotlin compilada seguida do parser web aceitou R$ 150,50, mas o gerador também retornou links para `0.0`, `0.001`, `-1.0` e `10000000000.0`. O parser retornou erro `field: v` nos quatro casos. Recuse quantias inválidas antes de gerar o link, inclusive frações de centavo, sem alterar valores válidos. Uma validade explícita deve ser positiva para evitar criar link expirado no ato. Adicione regressões diretas.

## Task 2.2 — Segunda revisão

- A primeira execução da revisão teve 2 falhas JUnit `expected:<true> but was:<false>` porque `parseHash` recebeu a URL completa. A extração do fragmento corrigiu o resultado, mas o teste agora contém um parser JSON próprio e escaping de JavaScript desnecessários.
- Mantenha a chamada real ao parser e os mesmos casos, mas use um script Node fixo via `node -e` com asserções nativas `node:assert/strict`. Passe URL, relógio e campos esperados como argumentos separados do `ProcessBuilder`, extraia `new URL(url).hash` no script e deixe o JUnit validar a saída do processo. Retire o parser JSON e a interpolação da URL no código JavaScript. Preserve os testes de entrada inválida.


## Task 2.2 — Aprovada

- `testDebugUnitTest assembleDebug` terminou com `BUILD SUCCESSFUL`. Reexecutei os 9 testes JUnit, todos aprovados.
- Os testes passam links gerados pelo caso de uso Kotlin ao Node, que chama o parser real da Fase 1 e confere o valor, os campos com acentos e a expiração absoluta em milissegundos. Sem validade, o Kotlin omite `exp`.
- O app usa `android.util.Base64` com `URL_SAFE`, `NO_WRAP` e `NO_PADDING`. Os testes JVM usam o encoder equivalente do JDK. O gerador rejeita valores zerados, negativos, acima do limite e com fração de centavo antes de montar o link.

## Task 2.3 — Primeira revisão

- O Gradle passou com 20 testes, mas o teste de 12 dígitos confirma um erro de comportamento. `CurrencyMask.format("1234567890123")` retorna `1.234.567.890,12`. `CurrencyMask.toCents("-1,00")` retorna `100`, e `CurrencyMask.toCents("12a3")` retorna `123`. Recuse entrada monetária malformada, negativa ou acima do limite, sem convertê-la em outra quantia. O botão deve ficar desabilitado enquanto houver uma entrada rejeitada. Preserve a digitação em centavos e a colagem de BRL bem formado, como `R$ 1.234,56`.
- O `OutlinedTextField` usa o valor já formatado como estado editável e reaplica a máscara a cada digitação, sem mapear a posição do cursor. Use estado de dígitos e `VisualTransformation` com mapeamento de offsets ou uma abordagem equivalente que preserve inserção e exclusão ao redor de vírgula e separadores. Cubra limite, colagem e mapeamento em testes JVM.
- `ChargeFormData` aceita `pixKey = "chave com espaço"` ou `"a".repeat(78)`, e o parser web rejeita as duas. Valide a estrutura mínima da chave com as mesmas regras do parser web, mantendo a chave íntegra após remover apenas espaços nas extremidades.
- Preserve persistência de chave, nome e cidade e as quatro opções de validade.


## Task 2.3 — Aprovada

- `testDebugUnitTest assembleDebug` terminou com `BUILD SUCCESSFUL`. Reexecutei os 30 testes JUnit, todos aprovados.
- Os testes cobrem máscara em centavos, colagem de BRL, posições do cursor, limite monetário e bloqueio para chave vazia ou malformada e valor vazio, zerado ou inválido.
- A revisão confirmou que o formulário restaura e salva automaticamente chave, nome e cidade em `SharedPreferences`. O valor usa estado do formulário e as quatro opções de validade mapeiam para nulo, 15, 60 e 1440 minutos.


## Task 2.4 — Aprovada

- `testDebugUnitTest assembleDebug --rerun-tasks` terminou com `BUILD SUCCESSFUL`, 41 tarefas Gradle executadas e 34 testes JUnit aprovados, sem falhas ou skips. Os 38 testes Node da Fase 1 também passaram.
- A revisão confirmou que o botão entrega a cobrança válida ao gerador e inicia `Intent.createChooser` com `ACTION_SEND`, `text/plain` e a mensagem no `EXTRA_TEXT`. A validação do chooser foi por inspeção do código e build, sem disparar compartilhamento em um dispositivo.
- A execução independente das classes Kotlin compiladas, com encoder JVM, produziu mensagens para R$ 0,01, R$ 50,00, R$ 1.234,56 e R$ 9.999.999.999,99. O parser web confirmou o mesmo valor exibido, os dados com acentos e a validade absoluta de uma hora em todos os links.
- O APK `android/app/build/outputs/apk/debug/app-debug.apk` passou no `apksigner verify`. O manifesto empacotado identifica `br.com.chavepixvalor`, API mínima 24, alvo 35 e `MainActivity` como entrada.
- `BASE_CHECKOUT_URL` mantém o placeholder solicitado. A URL pública do checkout deve ser configurada antes de distribuir links reais.

## Melhorias finais do Android — Aprovadas

- `testDebugUnitTest assembleDebug` terminou com `BUILD SUCCESSFUL` e 34 testes JUnit aprovados.
- Reinstalei o APK de debug no Galaxy M15 por ADB. A captura em tema escuro mostrou relógio e ícones claros sobre o fundo escuro, com o formulário inteiramente visível.
- No seletor nativo, o link da cobrança fictícia de R$ 50,00 começou com `https://SEU-USUARIO.github.io/pix-link/#p=`. O parser web decodificou o valor e a chave de teste.

# Evoluções do checkout e do app

## Etapa 1 — Favicon e previews

- Node aprovou 38 testes. O Playwright abriu o checkout local em 360 × 800, renderizou o QR e confirmou o SVG em HTTP 200 e os metadados de preview. Nenhuma requisição respondeu 404.

## Ajuste desktop do checkout

- Playwright confirmou cartão centralizado com 440 px em 1366 × 768 e 328 px em 360 × 800, sem rolagem horizontal, falhas de rede ou erros JavaScript. Node aprovou 38 testes.

## Evoluções Android e QA no Galaxy M15

- Gradle aprovou os 42 testes JVM e montou o APK instalado via ADB. No aparelho, cadastrei a chave fictícia, preenchi o Link Rápido pelo chip e conferi uma cobrança de R$ 50,00. Testei cancelar e confirmar a exclusão da chave fictícia, preservando a chave existente, e alternar claro → escuro → claro.

## Publicação do Pix Link

- GitHub Pages publica o conteúdo de `web/` a partir da branch derivada `gh-pages`. O deploy foi concluído e o Playwright confirmou os dois tamanhos no endereço público.
- O APK emitido usa `https://jonascoesilva.github.io/pix-link/`. Validei o host, o caminho e o valor de R$ 50,00 do fragmento da cobrança no compartilhamento nativo.

## Material You e ação de excluir

- Mantive Dynamic Color no Android 12+ com paleta esmeralda de fallback e formas arredondadas nos componentes. Gradle aprovou os 42 testes e o APK foi reinstalado no Galaxy M15.
- No aparelho, a lixeira identificou a chave fictícia. Cancelar preservou a chave e confirmar removeu apenas essa chave, mantendo a outra entrada.

## Checkout desktop com sombra suave

- Node aprovou 38 testes. Playwright validou o checkout em 1366 × 768 com cartão centralizado de 440 px, sombra desktop e formulário de pagamento inteiro na tela. Em 360 × 800, manteve 328 px e a sombra original, sem falhas de rede ou erros JavaScript.
