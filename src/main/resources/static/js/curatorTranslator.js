(() => {
    const TRANSLATE_ENDPOINT = '/api/translate';

    function getAuthToken() {
        const candidateKeys = ['token', 'jwt', 'jwtToken', 'authToken', 'accessToken', 'escapehub_token'];
        for (const key of candidateKeys) {
            const val = localStorage.getItem(key);
            if (val && val.trim()) {
                return val.trim();
            }
        }
        return null;
    }

    function resolveMountContainer() {
        const explicitSlot = document.getElementById('translator-slot');
        if (explicitSlot) {
            return explicitSlot;
        }

        const missionEl = document.querySelector(
            '#mission-panel, #missions-panel, .mission-panel, .missions-panel, [id*="mission"], [class*="mission"]'
        );
        if (missionEl && missionEl.parentElement) {
            const slot = document.createElement('div');
            slot.id = 'translator-slot';
            missionEl.insertAdjacentElement('afterend', slot);
            return slot;
        }

        const sidebar = document.querySelector('.sidebar, aside');
        if (sidebar) {
            const slot = document.createElement('div');
            slot.id = 'translator-slot';
            sidebar.appendChild(slot);
            return slot;
        }

        return null;
    }

    function initCuratorTranslator() {
        const container = resolveMountContainer();
        if (!container || container.dataset.translatorInitialized === 'true') {
            return;
        }
        container.dataset.translatorInitialized = 'true';

        container.innerHTML = `
            <section class="curator-translator-panel" aria-label="Μεταφραστής Επιμελητή">
                <div class="curator-translator-header">
                    <h2>🇫🇷→🇬🇷 Μεταφραστής Επιμελητή</h2>
                    <span class="curator-translator-badge">FR → EL</span>
                </div>

                <div class="curator-translator-input-wrap">
                    <textarea
                        id="curator-translator-input"
                        class="curator-translator-input"
                        rows="2"
                        maxlength="500"
                        placeholder="Επικολλήστε τη γαλλική σημείωση από την καρτέλα [I]..."
                    ></textarea>
                    <button
                        type="button"
                        id="curator-translator-clear"
                        class="curator-translator-clear"
                        title="Καθαρισμός"
                        aria-label="Καθαρισμός κειμένου"
                    >✕</button>
                </div>

                <div class="curator-translator-actions">
                    <button type="button" id="curator-translator-btn" class="curator-translator-btn">
                        Μετάφραση
                    </button>
                    <span class="curator-translator-hint">Enter για μετάφραση</span>
                </div>

                <div id="curator-translator-output" class="curator-translator-output is-empty">
                    Η ελληνική μετάφραση θα εμφανιστεί εδώ.
                </div>
            </section>
        `;

        const inputEl = container.querySelector('#curator-translator-input');
        const clearBtn = container.querySelector('#curator-translator-clear');
        const translateBtn = container.querySelector('#curator-translator-btn');
        const outputEl = container.querySelector('#curator-translator-output');

        ['keydown', 'keyup', 'keypress'].forEach((eventName) => {
            inputEl.addEventListener(eventName, (e) => {
                e.stopPropagation();
                if (eventName === 'keydown' && e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    performTranslation();
                }
            });
        });

        clearBtn.addEventListener('click', () => {
            inputEl.value = '';
            outputEl.className = 'curator-translator-output is-empty';
            outputEl.textContent = 'Η ελληνική μετάφραση θα εμφανιστεί εδώ.';
            inputEl.focus();
        });

        translateBtn.addEventListener('click', performTranslation);

        async function performTranslation() {
            const rawText = inputEl.value.trim();
            if (!rawText) {
                outputEl.className = 'curator-translator-output is-error';
                outputEl.textContent = 'Επικολλήστε πρώτα μια γαλλική φράση προς μετάφραση.';
                inputEl.focus();
                return;
            }

            translateBtn.disabled = true;
            outputEl.className = 'curator-translator-output is-loading';
            outputEl.textContent = 'Μετάφραση...';

            try {
                const params = new URLSearchParams({
                    text: rawText,
                    from: 'fr',
                    to: 'el'
                });

                const headers = { Accept: 'application/json' };
                const token = getAuthToken();
                if (token) {
                    headers['Authorization'] = `Bearer ${token}`;
                }

                const response = await fetch(`${TRANSLATE_ENDPOINT}?${params.toString()}`, {
                    method: 'GET',
                    headers
                });

                const data = await response.json().catch(() => ({}));
                if (!response.ok) {
                    throw new Error(data.error || `Σφάλμα μετάφρασης (${response.status})`);
                }

                outputEl.className = 'curator-translator-output';
                outputEl.textContent = data.translatedText || 'Δεν βρέθηκε μετάφραση.';
            } catch (err) {
                outputEl.className = 'curator-translator-output is-error';
                outputEl.textContent = err.message || 'Αποτυχία σύνδεσης με τον μεταφραστή.';
            } finally {
                translateBtn.disabled = false;
            }
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initCuratorTranslator);
    } else {
        initCuratorTranslator();
    }
})();