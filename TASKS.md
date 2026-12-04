\# Plano de Execução: Link de Pagamento Pix (Web Checkout + App Android)



> \*\*Instruções para os Agentes:\*\*

> - `\[ ]` Pendente (Próxima tarefa para o \*\*OpenCode\*\*)

> - `\[\~]` Em Revisão (Aguardando validação e testes do \*\*Codex\*\*)

> - `\[x]` Concluído e Aprovado (Pronto para commit do \*\*Claude Code\*\*)



\---



\## Fase 1: Motor Pix e Checkout Web (`/web`)

\*Objetivo: Criar a página estática que lê o hash `#p=` da URL, exibe os dados da cobrança e gera o Pix Copia e Cola oficial do Banco Central.\*



\- \[x] \*\*Task 1.1: Implementar o gerador de Payload BR Code (EMV) em JS puro (`/web/pix-emv.js`)\*\*

&#x20; - Criar função que recebe `{ chave, nome, cidade, valor, txid }`.

&#x20; - Normalizar `nome` (remover acentos, uppercase, max 25 chars) e `cidade` (remover acentos, uppercase, max 15 chars).

&#x20; - Formatar `valor` com duas casas decimais e ponto (ex: `"150.50"`).

&#x20; - Montar os campos TLV (`00`, `26`, `52`, `53`, `54`, `58`, `59`, `60`, `62`) e calcular o CRC16-CCITT (`0x1021`, init `0xFFFF`, 4 chars hex maiúsculos) no campo `63`.

&#x20; - \*\*Critério de Aceite (QA):\*\* Criar teste unitário simples em Node.js validando que o CRC16 e o payload batem com um BR Code real válido.



\- \[x] \*\*Task 1.2: Criar leitor de URL Hash e validação de segurança (`/web/url-parser.js`)\*\*

&#x20; - Ler `window.location.hash` buscando `#p=<BASE64URL>`.

&#x20; - Decodificar Base64URL (suportando caracteres UTF-8) para objeto JSON `{ k, n, c, v, exp }`.

&#x20; - Validar se campos obrigatórios existem (`k`, `n`, `v`) e se `exp` (quando presente) não está expirado.

&#x20; - Sanitizar strings para evitar injeção de HTML/XSS.

&#x20; - \*\*Critério de Aceite (QA):\*\* Testar com hash válido, hash corrompido, hash expirado e tentativa de script XSS no nome.



\- \[x] \*\*Task 1.3: Construir a interface Mobile-First de Checkout (`/web/index.html` e `/web/style.css`)\*\*

&#x20; - Layout limpo, centralizado, responsivo para celulares (estilo comprovante bancário moderno).

&#x20; - Exibir: Nome do Recebedor, Cidade, Valor em destaque (`R$ 0,00`), área para QR Code e botão principal \*\*"Copiar Código Pix"\*\*.

&#x20; - Adicionar tela de estado de erro amigável caso o link seja inválido ou esteja expirado.

&#x20; - \*\*Critério de Aceite (QA):\*\* Verificar responsividade em viewport mobile (360x800) e contraste visual.



\- \[x] \*\*Task 1.4: Integrar lógica da tela, QR Code e Clipboard (`/web/app.js`)\*\*

&#x20; - Conectar `url-parser.js` + `pix-emv.js` ao carregar a página.

&#x20; - Renderizar o QR Code do payload EMV usando biblioteca leve via CDN ou canvas local (ex: `qrcodejs` ou `kjua`).

&#x20; - Implementar botão "Copiar Código Pix" usando `navigator.clipboard.writeText()` com fallback para `document.execCommand('copy')` e feedback visual ("Código copiado!").

&#x20; - \*\*Critério de Aceite (QA):\*\* Simular abertura de URL completa no browser/Playwright, clicar em copiar e verificar se o texto copiado começa com `000201` e contém o valor correto.



\---



\## Fase 2: App Android Gerador de Link (`/android`)

\*Objetivo: Criar o aplicativo Android que coleta os dados da cobrança, gera o link com `#p=` e abre o menu de compartilhamento do celular.\*



\- \[ ] \*\*Task 2.1: Configurar estrutura base do projeto Android (`/android`)\*\*

&#x20; - Inicializar projeto Gradle com Kotlin e Jetpack Compose (Material 3).

&#x20; - Definir constante `BASE\_CHECKOUT\_URL` em arquivo de configuração (placeholder `https://github.io`).

&#x20; - \*\*Critério de Aceite (QA):\*\* Rodar `./gradlew assembleDebug` sem erros.



\- \[ ] \*\*Task 2.2: Criar lógica de codificação e geração do Link (`/android/.../domain/LinkGeneratorUseCase.kt`)\*\*

&#x20; - Criar data class `PixCharge(val key: String, val name: String, val city: String, val amount: Double, val expirationMinutes: Int?)`.

&#x20; - Serializar para JSON compacto (`{ "k": ..., "n": ..., "c": ..., "v": ..., "exp": ... }`) e codificar em Base64 URL-Safe sem padding (`Base64.URL\_SAFE or Base64.NO\_WRAP or Base64.NO\_PADDING`).

&#x20; - Retornar URL completa: `$BASE\_CHECKOUT\_URL#p=$encoded`.

&#x20; - \*\*Critério de Aceite (QA):\*\* Teste unitário JUnit verificando se o Base64 gerado pelo Kotlin é decodificado perfeitamente pelo código JS da Fase 1.



\- \[ ] \*\*Task 2.3: Construir tela principal e persistência local (`/android/.../ui/MainScreen.kt`)\*\*

&#x20; - Salvar automaticamente Chave Pix, Nome e Cidade do usuário no `DataStore` ou `SharedPreferences` para ele não precisar redigitar toda vez que for cobrar.

&#x20; - Campos na tela: Chave Pix, Nome do Recebedor, Cidade, Valor (`R$` com máscara monetária) e seletor opcional de validade (Sem validade, 15 min, 1 hora, 24 horas).

&#x20; - Botão de destaque: \*\*"Gerar e Compartilhar Link"\*\*.

&#x20; - \*\*Critério de Aceite (QA):\*\* Validar máscara de moeda e bloqueio de geração se chave ou valor estiverem vazios/zerados.



\- \[ ] \*\*Task 2.4: Implementar compartilhamento nativo Android (`Intent.ACTION\_SEND`)\*\*

&#x20; - Ao clicar no botão principal, gerar o link e disparar `Intent.createChooser` com texto formatado (ex: \*"Olá! Segue o link para pagamento Pix no valor de R$ 50,00: https://..."\*).

&#x20; - \*\*Critério de Aceite (QA):\*\* Build final `./gradlew testDebugUnitTest assembleDebug` passando 100% e registro final aprovado em `QA\_REPORT.md`.



