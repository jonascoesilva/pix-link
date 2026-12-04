/*
 * app.js
 * Integração da tela de checkout Pix: lê o hash `#p=...`, monta o BR Code,
 * desenha o QR Code e implementa a cópia do "Pix Copia e Cola".
 *
 * Dependências carregadas antes deste arquivo:
 *   - pix-emv.js      -> PixEMV
 *   - url-parser.js   -> PixURL
 *   - vendor/qrcode-generator.js -> qrcode
 */
(function (root, factory) {
  'use strict';

  if (typeof module === 'object' && module.exports) {
    module.exports = factory(require('./pix-emv.js'), require('./url-parser.js'));
  } else {
    root.PixApp = factory(root.PixEMV, root.PixURL);
    root.PixApp.start();
  }
})(typeof globalThis !== 'undefined' ? globalThis : this, function (PixEMV, PixURL) {
  'use strict';

  var FALLBACK_CITY = 'BRASIL';
  var COPY_RESET_MS = 2600;
  var QR_SIZE = 512;
  var QR_QUIET_ZONE = 4;
  var QR_DARK = '#14202b';
  var QR_LIGHT = '#ffffff';
  var COPY_ERROR =
    'Não foi possível copiar. Toque e segure o código Pix para copiar manualmente.';

  var state = {
    payload: '',
    expiresAt: null,
    expirationTimer: null,
    copyTimer: null,
    copying: false,
    copyRequestId: 0,
    initialized: false,
    qrPlaceholder: null
  };

  var els = {};

  /**
   * Formata um valor em reais no padrão brasileiro (ex.: "R$ 1.234,56").
   * Implementação própria para não depender do locale do navegador.
   * @param {number} amount
   * @returns {string}
   */
  function formatCurrency(amount) {
    var cents = Math.round(Number(amount) * 100);

    if (!isFinite(cents) || cents < 0) cents = 0;

    var digits = String(cents);

    while (digits.length < 3) {
      digits = '0' + digits;
    }

    var integer = digits.slice(0, -2).replace(/^0+(?=\d)/, '');
    var fraction = digits.slice(-2);

    integer = integer.replace(/\B(?=(\d{3})+(?!\d))/g, '.');

    return 'R$ ' + integer + ',' + fraction;
  }

  /**
   * Converte os dados validados do link em um BR Code oficial.
   * O campo 60 (cidade) é obrigatório no EMV; quando o link não informa
   * cidade, usa-se "BRASIL" apenas para manter o payload válido.
   * @param {{k: string, n: string, c?: string, v: number}} data
   * @returns {string}
   */
  function buildPixPayload(data) {
    if (!PixEMV || typeof PixEMV.buildPayload !== 'function') {
      throw new Error('Gerador de BR Code indisponível.');
    }

    return PixEMV.buildPayload({
      chave: data.k,
      nome: data.n,
      cidade: data.c || FALLBACK_CITY,
      valor: data.v
    });
  }

  /**
   * Desenha o QR Code do payload em um canvas local (sem requisições externas).
   * @param {HTMLElement} container
   * @param {string} payload
   * @returns {boolean} true quando o QR Code foi renderizado
   */
  function renderQrCode(container, payload) {
    if (!container || typeof qrcode !== 'function') return false;

    // O payload do Pix é ASCII, mas o gerador usa UTF-8 por segurança.
    if (qrcode.stringToBytesFuncs && qrcode.stringToBytesFuncs['UTF-8']) {
      qrcode.stringToBytes = qrcode.stringToBytesFuncs['UTF-8'];
    }

    var qr = qrcode(0, 'M');
    qr.addData(payload, 'Byte');
    qr.make();

    var modules = qr.getModuleCount();
    var total = modules + QR_QUIET_ZONE * 2;
    var moduleSize = Math.max(1, Math.floor(QR_SIZE / total));
    var size = total * moduleSize;

    var canvas = document.createElement('canvas');
    canvas.width = size;
    canvas.height = size;
    canvas.setAttribute('role', 'img');
    canvas.setAttribute('aria-label', 'QR Code para pagamento Pix');

    var ctx = canvas.getContext('2d');

    if (!ctx) return false;

    ctx.fillStyle = QR_LIGHT;
    ctx.fillRect(0, 0, size, size);
    ctx.fillStyle = QR_DARK;

    for (var row = 0; row < modules; row++) {
      for (var col = 0; col < modules; col++) {
        if (!qr.isDark(row, col)) continue;

        ctx.fillRect(
          (col + QR_QUIET_ZONE) * moduleSize,
          (row + QR_QUIET_ZONE) * moduleSize,
          moduleSize,
          moduleSize
        );
      }
    }

    while (container.firstChild) {
      container.removeChild(container.firstChild);
    }

    container.appendChild(canvas);
    container.classList.add('is-filled');

    return true;
  }

  /**
   * Cópia usando `document.execCommand('copy')` para navegadores/contextos
   * sem a Clipboard API.
   * @param {string} text
   * @returns {boolean}
   */
  function legacyCopy(text) {
    var textarea = document.createElement('textarea');

    textarea.value = text;
    textarea.setAttribute('readonly', '');
    textarea.setAttribute('aria-hidden', 'true');
    textarea.style.position = 'fixed';
    textarea.style.top = '0';
    textarea.style.left = '-9999px';
    textarea.style.opacity = '0';

    document.body.appendChild(textarea);

    var selection = document.getSelection ? document.getSelection() : null;
    var previousRange =
      selection && selection.rangeCount > 0 ? selection.getRangeAt(0) : null;
    var copied = false;

    try {
      textarea.select();
      if (typeof textarea.setSelectionRange === 'function') {
        textarea.setSelectionRange(0, textarea.value.length);
      }
      copied = document.execCommand('copy');
    } catch (err) {
      copied = false;
    }

    document.body.removeChild(textarea);

    if (selection) {
      selection.removeAllRanges();
      if (previousRange) selection.addRange(previousRange);
    }

    return copied;
  }

  /**
   * Copia o texto usando a Clipboard API, com fallback para `execCommand`.
   * @param {string} text
   * @param {function(): boolean} [isCurrent] indica se a cópia ainda pertence
   *   à cobrança exibida; o fallback é ignorado quando a cobrança mudou.
   * @returns {Promise<boolean>}
   */
  function copyText(text, isCurrent) {
    if (!text) return Promise.resolve(false);

    var clipboard = typeof navigator !== 'undefined' ? navigator.clipboard : null;

    function stillCurrent() {
      return typeof isCurrent !== 'function' || isCurrent();
    }

    if (clipboard && typeof clipboard.writeText === 'function') {
      try {
        return Promise.resolve(clipboard.writeText(text)).then(
          function () {
            return true;
          },
          function () {
            // A rejeição pode chegar depois da troca de cobrança; escrever o
            // payload antigo sobrescreveria o clipboard da cobrança atual.
            if (!stillCurrent()) return false;

            return legacyCopy(text);
          }
        );
      } catch (err) {
        // Alguns navegadores expõem a API mas a bloqueiam; tenta o fallback.
      }
    }

    return Promise.resolve(legacyCopy(text));
  }

  /**
   * Atualiza a mensagem de status abaixo do botão.
   * @param {string} message
   * @param {boolean} isError
   */
  function setStatus(message, isError) {
    if (!els.copyStatus) return;

    els.copyStatus.textContent = message;

    if (isError) {
      els.copyStatus.classList.add('is-error');
    } else {
      els.copyStatus.classList.remove('is-error');
    }
  }

  /** Cancela o temporizador que restaura o feedback de cópia. */
  function cancelCopyFeedback() {
    if (!state.copyTimer) return;

    clearTimeout(state.copyTimer);
    state.copyTimer = null;
  }

  /** Restaura o texto do botão e limpa o feedback de cópia. */
  function resetCopyFeedback() {
    cancelCopyFeedback();

    if (els.copyButtonLabel) {
      els.copyButtonLabel.textContent = 'Copiar Código Pix';
    }
    if (els.copyButton) {
      els.copyButton.classList.remove('is-copied');
    }

    setStatus('', false);
  }

  /** Esconde e limpa o campo de cópia manual. */
  function hideManualCopy() {
    if (els.manualCopy) {
      els.manualCopy.hidden = true;
    }
    if (els.manualPayload) {
      els.manualPayload.value = '';
    }
  }

  /**
   * Exibe o payload em um campo somente leitura quando as APIs de cópia
   * falham, permitindo que o usuário selecione o código manualmente.
   * @param {string} payload
   */
  function showManualCopy(payload) {
    if (!els.manualCopy || !els.manualPayload) return;

    els.manualPayload.value = payload;
    els.manualCopy.hidden = false;

    try {
      els.manualPayload.focus();
      if (typeof els.manualPayload.select === 'function') {
        els.manualPayload.select();
      }
    } catch (err) {
      // O campo continua disponível mesmo se o navegador negar o foco.
    }
  }

  /** Remove o QR Code anterior e restaura o placeholder original. */
  function clearQrCode() {
    if (!els.qrCode) return;

    els.qrCode.classList.remove('is-filled');

    while (els.qrCode.firstChild) {
      els.qrCode.removeChild(els.qrCode.firstChild);
    }

    if (state.qrPlaceholder) {
      els.qrCode.appendChild(state.qrPlaceholder.cloneNode(true));
    }
  }

  /** Limpa todos os dados visíveis da cobrança anterior. */
  function clearCheckout() {
    // Invalida feedback de cópia pendente e a validade da cobrança anterior.
    state.copyRequestId += 1;
    state.copying = false;
    state.payload = '';
    state.expiresAt = null;
    clearTimeout(state.expirationTimer);
    state.expirationTimer = null;
    if (els.expirationBadge) els.expirationBadge.hidden = true;
    resetCopyFeedback();
    hideManualCopy();
    clearQrCode();

    if (els.amount) els.amount.textContent = 'R$ 0,00';
    if (els.receiverName) els.receiverName.textContent = '—';
    if (els.receiverCity) els.receiverCity.textContent = '—';
    if (els.cityRow) els.cityRow.hidden = false;

    if (els.copyButton) {
      els.copyButton.disabled = true;
      els.copyButton.removeAttribute('aria-label');
    }

    if (typeof document !== 'undefined') {
      document.title = 'Pagamento Pix';
    }
  }

  /** Atualiza a validade com base no relógio, mesmo se a aba ficou suspensa. */
  function updateExpiration() {
    if (state.expiresAt === null) return;

    clearTimeout(state.expirationTimer);
    var remaining = state.expiresAt - Date.now();

    if (remaining <= 0) {
      clearCheckout();
      showError('Este link Pix expirou.', 'expired');
      if (els.errorTitle) els.errorTitle.focus();
      return;
    }

    if (els.expirationCountdown) {
      var totalSeconds = Math.ceil(remaining / 1000);
      var hours = Math.floor(totalSeconds / 3600);
      var minutes = String(Math.floor(totalSeconds / 60) % 60).padStart(2, '0');
      var seconds = String(totalSeconds % 60).padStart(2, '0');
      els.expirationCountdown.textContent = (hours ? hours + ':' : '') + minutes + ':' + seconds;
    }

    state.expirationTimer = setTimeout(updateExpiration, remaining % 1000 || 1000);
  }

  /** Executa a cópia do payload e exibe o feedback visual. */
  function handleCopy() {
    if (state.expiresAt !== null && state.expiresAt <= Date.now()) updateExpiration();
    if (!state.payload || state.copying) return;

    var payload = state.payload;
    var requestId = ++state.copyRequestId;

    state.copying = true;
    cancelCopyFeedback();

    var copyPromise;

    try {
      copyPromise = copyText(payload, function () {
        return requestId === state.copyRequestId && payload === state.payload;
      });
    } catch (err) {
      copyPromise = Promise.resolve(false);
    }

    copyPromise.then(
      function (copied) {
        // Ignora o resultado se a cobrança mudou enquanto a cópia ocorria.
        if (requestId !== state.copyRequestId || payload !== state.payload) return;

        state.copying = false;

        if (!copied) {
          showManualCopy(payload);
          setStatus(COPY_ERROR, true);
          return;
        }

        hideManualCopy();

        if (els.copyButtonLabel) {
          els.copyButtonLabel.textContent = 'Código copiado!';
        }
        if (els.copyButton) {
          els.copyButton.classList.add('is-copied');
        }

        setStatus('Código copiado!', false);
        state.copyTimer = setTimeout(resetCopyFeedback, COPY_RESET_MS);
      },
      function () {
        if (requestId !== state.copyRequestId || payload !== state.payload) return;

        state.copying = false;
        showManualCopy(payload);
        setStatus(COPY_ERROR, true);
      }
    );
  }

  /**
   * Exibe a tela de erro amigável.
   * @param {string} message
   * @param {string} [reason]
   */
  function showError(message, reason) {
    if (!els.checkout || !els.errorView) return;

    els.checkout.hidden = true;
    els.errorView.hidden = false;

    if (els.errorTitle) {
      els.errorTitle.textContent = reason === 'expired' ? 'Link expirado' : 'Link inválido';
    }
    if (els.errorMessage) {
      els.errorMessage.textContent = message || 'Não foi possível abrir esta cobrança Pix.';
    }
  }

  /**
   * Preenche a tela de checkout com os dados da cobrança.
   * @param {{k: string, n: string, c: string, v: number, exp: number|null}} data
   * @param {string} payload
   */
  function renderCheckout(data, payload) {
    var amount = formatCurrency(data.v);

    if (els.amount) els.amount.textContent = amount;
    if (els.receiverName) els.receiverName.textContent = data.n;
    if (els.receiverCity) els.receiverCity.textContent = data.c || '—';
    if (els.cityRow) els.cityRow.hidden = !data.c;

    if (els.copyButton) {
      els.copyButton.disabled = false;
      els.copyButton.setAttribute('aria-label', 'Copiar Código Pix de ' + amount);
    }

    if (els.qrCode) {
      var qrRendered = false;

      try {
        qrRendered = renderQrCode(els.qrCode, payload);
      } catch (err) {
        qrRendered = false;
      }

      if (!qrRendered) {
        setStatus('QR Code indisponível. Use o botão para copiar o código Pix.', false);
      }
    }

    els.checkout.hidden = false;
    els.errorView.hidden = true;

    document.title = 'Pix ' + amount + ' - ' + data.n;

    state.expiresAt = data.exp;
    if (state.expiresAt !== null) {
      if (els.expirationTime && els.expirationBadge) {
        var deadline = new Date(state.expiresAt);
        els.expirationTime.dateTime = deadline.toISOString();
        els.expirationTime.textContent = deadline.toLocaleTimeString('pt-BR', {
          hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
        });
        els.expirationBadge.hidden = false;
      }
      updateExpiration();
    }
  }

  /**
   * Lê e renderiza a cobrança do hash informado. Também é chamada quando o
   * hash muda, garantindo que checkout, QR Code e payload copiado fiquem
   * sempre sincronizados com a URL atual.
   * @param {string} hash
   */
  function loadCharge(hash) {
    clearCheckout();

    if (!PixURL || typeof PixURL.parseHash !== 'function') {
      showError('Não foi possível carregar o leitor de links Pix.');
      return;
    }

    var result = PixURL.parseHash(hash);

    if (!result.ok) {
      showError(result.error, result.reason);
      return;
    }

    var payload;

    try {
      payload = buildPixPayload(result.data);
    } catch (err) {
      showError('Não foi possível gerar o código Pix desta cobrança.');
      return;
    }

    state.payload = payload;
    renderCheckout(result.data, payload);
  }

  /** Trata a navegação para outro link `#p=...` na mesma aba. */
  function handleHashChange() {
    var hash = typeof window !== 'undefined' && window.location
      ? window.location.hash
      : '';

    loadCharge(hash);
  }

  /** Inicializa a tela a partir do hash da URL. */
  function init() {
    if (state.initialized) return;
    state.initialized = true;

    els = {
      checkout: document.getElementById('checkout-view'),
      errorView: document.getElementById('error-view'),
      errorTitle: document.getElementById('error-title'),
      errorMessage: document.getElementById('error-message'),
      amount: document.getElementById('amount'),
      receiverName: document.getElementById('receiver-name'),
      receiverCity: document.getElementById('receiver-city'),
      cityRow: document.getElementById('city-row'),
      expirationBadge: document.getElementById('expiration-badge'),
      expirationCountdown: document.getElementById('expiration-countdown'),
      expirationTime: document.getElementById('expiration-time'),
      qrCode: document.getElementById('qr-code'),
      copyButton: document.getElementById('copy-button'),
      copyButtonLabel: document.getElementById('copy-button-label'),
      copyStatus: document.getElementById('copy-status'),
      manualCopy: document.getElementById('manual-copy'),
      manualPayload: document.getElementById('pix-payload')
    };

    if (!els.checkout || !els.errorView) return;

    if (els.qrCode) {
      var placeholder = els.qrCode.querySelector
        ? els.qrCode.querySelector('.qr-placeholder')
        : null;

      state.qrPlaceholder = placeholder ? placeholder.cloneNode(true) : null;
    }

    if (els.copyButton) {
      els.copyButton.addEventListener('click', handleCopy);
    }

    if (typeof window.addEventListener === 'function') {
      window.addEventListener('hashchange', handleHashChange);
      window.addEventListener('pageshow', updateExpiration);
    }
    document.addEventListener('visibilitychange', updateExpiration);

    loadCharge(window.location.hash);
  }

  /** Aguarda o DOM estar pronto e inicia a integração. */
  function start() {
    if (typeof document === 'undefined') return;

    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', init);
    } else {
      init();
    }
  }

  return {
    start: start,
    init: init,
    formatCurrency: formatCurrency,
    buildPixPayload: buildPixPayload,
    renderQrCode: renderQrCode,
    copyText: copyText
  };
});
