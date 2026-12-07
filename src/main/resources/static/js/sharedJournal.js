(() => {
    let lastRenderedSignature = '';

    function resolveAuthorHexColor(entry) {
        let raw = entry && entry.color ? entry.color : '';
        if (!raw && entry && entry.author) {
            if (typeof playerState !== 'undefined' && playerState.nickname === entry.author && playerState.color) {
                raw = playerState.color;
            } else if (typeof networkPlayers !== 'undefined') {
                for (const p of networkPlayers.values()) {
                    if (p && p.nickname === entry.author && p.color) {
                        raw = p.color;
                        break;
                    }
                }
            }
        }
        if (!raw) raw = '#38bdf8';
        if (typeof PlayerColors !== 'undefined' && typeof PlayerColors.toHex === 'function') {
            return PlayerColors.toHex(raw);
        }
        return raw;
    }

    function createEntryNode(entry, animate) {
        const li = document.createElement('li');
        if (!animate) {
            li.style.animation = 'none';
        }
        const msg = String(entry.message || '');

        if (entry.author && msg.startsWith(`${entry.author}:`)) {
            const authorSpan = document.createElement('span');
            authorSpan.style.color = resolveAuthorHexColor(entry);
            authorSpan.style.fontWeight = '700';
            authorSpan.textContent = `${entry.author}:`;

            const restText = msg.slice(entry.author.length + 1);
            li.append(authorSpan, document.createTextNode(restText));
        } else {
            li.textContent = msg;
        }
        return li;
    }

    function render(entries) {
        if (!Array.isArray(entries)) return;
        const list = document.getElementById('journal-list');
        if (!list) return;

        // Υπολογίζουμε μια υπογραφή των τρεχόντων δεδομένων· αν δεν άλλαξε τίποτα, δεν ξανακάνουμε render
        const signature = JSON.stringify(entries.map(e => [e.sequence, e.type, e.targetId, e.message, e.author, e.color]));
        if (signature === lastRenderedSignature) {
            return;
        }

        const previousCount = lastRenderedSignature ? list.children.length : 0;
        lastRenderedSignature = signature;

        const nodes = entries.map((entry, index) => {
            // Animation ΜΟΝΟ στα καινούργια items που προστέθηκαν τώρα
            const isNew = previousCount > 0 && index >= previousCount;
            return createEntryNode(entry, isNew);
        });

        list.replaceChildren(...nodes);
        list.scrollTop = list.scrollHeight;
    }

    function appendMessage(message) {
        const list = document.getElementById('journal-list');
        if (!list) return;
        const li = document.createElement('li');
        li.textContent = message;
        list.appendChild(li);
        list.scrollTop = list.scrollHeight;
    }

    window.SharedJournal = {
        render,
        appendMessage
    };

    window.addEventListener('ws:message', (event) => {
        const msg = event.detail;
        if (!msg || typeof msg !== 'object') return;
        if (msg.type === 'journal_state' && Array.isArray(msg.entries)) {
            render(msg.entries);
        } else if (msg.type === 'snapshot' && Array.isArray(msg.journal)) {
            render(msg.journal);
        }
    });
})();