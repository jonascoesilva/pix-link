# Arquitetura Multi-Agente: Codex (Orquestrador + QA) & OpenCode (Coder)

## Visão do Projeto (`C:\Users\hsqnd\chave-pix-valor`)
Sistema 100% client-side (Zero Backend) dividido em duas partes:
1. `/web`: Página estática (`index.html`, `style.css`, `app.js`, `pix-emv.js`) que lê `#p=<BASE64URL>` da URL, monta o payload oficial BR Code (EMV® QRCPS-MPM com CRC16-CCITT) e exibe Nome, Valor em R$, QR Code e botão "Copiar Código Pix".
2. `/android`: App Android (Kotlin + Jetpack Compose) que gera o link `https://SEU_USUARIO.github.io/chave-pix-valor/#p=<BASE64URL>` e compartilha via `Intent.ACTION_SEND`.

## Papéis e Fluxo de Trabalho

### 1. Codex (Você: Orquestrador & QA)
Você é o líder técnico deste repositório. **Você NÃO escreve o código de produção diretamente.**
Seu ciclo obrigatório para cada tarefa de `TASKS.md`:
1. **Delegar:** Chame o OpenCode via shell usando o modelo Big Pickle, passando apenas a próxima tarefa `[ ]` de `TASKS.md`:
   `opencode run --model opencode/big-pickle "Leia AGENTS.md e implemente estritamente a Task X.X de TASKS.md. Não altere outras tarefas."`
2. **Validar (QA):** Assim que o OpenCode terminar, inspecione o código gerado e execute os testes:
   - Na Fase 1 (`/web`): Use testes unitários Node.js para validar o CRC16 do Pix e use o **MCP Playwright** para abrir o `index.html` em viewport mobile com uma URL `#p=...` de teste, clicar em "Copiar Código Pix" e conferir o clipboard.
   - Na Fase 2 (`/android`): Rode `./gradlew testDebugUnitTest assembleDebug`.
3. **Decidir:**
   - **Se falhar:** Escreva o erro exato em `QA_REPORT.md` e mande o OpenCode corrigir:
     `opencode run --model opencode/big-pickle "Leia QA_REPORT.md e corrija os erros apontados na Task X.X."`
   - **Se passar:** Marque `[x]` em `TASKS.md`, registre a aprovação em `QA_REPORT.md`, faça um `git commit` limpo e avance para a próxima tarefa.


### 2. OpenCode (Coder)
- Execute apenas a tarefa solicitada no prompt.
- Siga rigorosamente o padrão EMV® QRCPS-MPM do Banco Central (`00`, `26`, `52`, `53`, `54`, `58`, `59`, `60`, `62`, `63` CRC16-CCITT `0x1021` init `0xFFFF`).
- Escreva código limpo, modular e sem bibliotecas pesadas desnecessárias.