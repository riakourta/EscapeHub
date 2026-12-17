// exhibitModal.js - Δυναμική φόρτωση εκθεμάτων (GET /api/exhibits) & Modal πληροφοριών με πλήκτρο I

const ExhibitInspector = (() => {
    const exhibitsById = new Map();
    const inspectedDenonStates = new Map(); // exhibitId -> 'verified' | 'decoy'
    let isLoaded = false;
    let activeExhibitId = null;
    let activeQrObserver = null;
    let denonLasersDisabled = Boolean(typeof window !== 'undefined' && window.denonLasersDisabled);

    function getAuthHeaders() {
        const tokenKey =
            typeof API_CONFIG !== 'undefined' && API_CONFIG.STORAGE_KEYS
                ? API_CONFIG.STORAGE_KEYS.TOKEN
                : 'jwtToken';
        const token = localStorage.getItem(tokenKey);
        const headers = { 'Content-Type': 'application/json' };
        if (token) {
            headers['Authorization'] = `Bearer ${token}`;
        }
        return headers;
    }

    function getCurrentRoomId() {
        if (typeof window !== 'undefined') {
            const path = (window.location.pathname || '').toLowerCase();
            if (path.includes('denon') || path.includes('room3')) {
                return 3;
            }
            if (path.includes('sully') || path.includes('room2')) {
                return 2;
            }
            if (typeof roomConfig !== 'undefined' && Number(roomConfig.roomId) > 0) {
                return Number(roomConfig.roomId);
            }
            if (document.body && document.body.dataset && document.body.dataset.roomId) {
                const parsed = Number(document.body.dataset.roomId);
                if (!Number.isNaN(parsed)) return parsed;
            }
        }
        return 1;
    }

    function sanitizeSullyDate(dateText) {
        if (!dateText) return 'Άγνωστη';
        const cleaned = String(dateText)
            .replace(/\s*\([^)]*(?:ανακαλ[υύ]φθ|ανασκαφ|μεταφορ[αά]|discovered|découvert)[^)]*\)/gi, '')
            .trim();
        return cleaned || 'Άγνωστη';
    }

    function getDenonExhibitState(exhibitId) {
        if (!exhibitId) return 'unlocked';
        if (window.DenonQrScanner && typeof window.DenonQrScanner.getStatus === 'function') {
            const status = window.DenonQrScanner.getStatus();
            if (status && Array.isArray(status.scannedIds) && status.scannedIds.includes(exhibitId)) {
                inspectedDenonStates.set(exhibitId, 'verified');
                return 'verified';
            }
        }
        return inspectedDenonStates.get(exhibitId) || 'unlocked';
    }

    function applyDenonStateToModal(cardEl, badgeEl, state) {
        if (!cardEl || !badgeEl) return;

        cardEl.classList.remove('state-locked', 'state-unlocked', 'state-inspected', 'state-decoy');
        badgeEl.classList.remove('state-locked', 'state-unlocked', 'state-inspected', 'state-decoy');

        if (state === 'verified') {
            cardEl.classList.add('state-inspected');
            badgeEl.classList.add('state-inspected');
            badgeEl.textContent = '✔ ΕΛΕΓΜΕΝΟ — QR Επαληθεύτηκε';
        } else if (state === 'decoy') {
            cardEl.classList.add('state-inspected', 'state-decoy');
            badgeEl.classList.add('state-inspected', 'state-decoy');
            badgeEl.textContent = '⚠ ΕΛΕΓΜΕΝΟ — Παγίδα (Decoy)';
        } else {
            cardEl.classList.add('state-unlocked');
            badgeEl.classList.add('state-unlocked');
            badgeEl.textContent = '🔓 ΞΕΚΛΕΙΔΩΜΕΝΟ — Έτοιμο για Έλεγχο';
        }
    }

    function observeQrResultForState(qrContainer, exhibitId, cardEl, stateBadgeEl) {
        if (activeQrObserver) {
            activeQrObserver.disconnect();
            activeQrObserver = null;
        }
        if (!qrContainer || typeof MutationObserver === 'undefined') return;

        const syncFromDom = () => {
            const resultEl = qrContainer.querySelector('.denon-qr-result');
            if (!resultEl) return;
            if (resultEl.classList.contains('denon-qr-result--valid')) {
                inspectedDenonStates.set(exhibitId, 'verified');
                applyDenonStateToModal(cardEl, stateBadgeEl, 'verified');
            } else if (resultEl.classList.contains('denon-qr-result--decoy')) {
                inspectedDenonStates.set(exhibitId, 'decoy');
                applyDenonStateToModal(cardEl, stateBadgeEl, 'decoy');
            }
        };

        activeQrObserver = new MutationObserver(syncFromDom);
        activeQrObserver.observe(qrContainer, {
            childList: true,
            subtree: true,
            attributes: true,
            attributeFilter: ['class']
        });
        syncFromDom();
    }

    async function loadExhibitsFromApi() {
        try {
            const roomId = getCurrentRoomId();
            const response = await fetch(`/api/exhibits?roomId=${roomId}`, {
                method: 'GET',
                headers: getAuthHeaders()
            });

            if (!response.ok) {
                throw new Error(`HTTP ${response.status}`);
            }

            const list = await response.json();
            if (!Array.isArray(list)) return;

            exhibitsById.clear();
            for (const item of list) {
                exhibitsById.set(item.id, item);

                // Ενημερώνουμε δυναμικά και το roomConfig.obstacles ώστε να μην υπάρχουν hardcoded ονόματα
                if (typeof roomConfig !== 'undefined' && Array.isArray(roomConfig.obstacles)) {
                    const localObs = roomConfig.obstacles.find(o => o.id === item.id);
                    if (localObs && item.label && !localObs.collected) {
                        localObs.label = item.label;
                    }
                }
            }
            isLoaded = true;
        } catch (err) {
            console.error('Αποτυχία φόρτωσης δεδομένων εκθεμάτων από /api/exhibits:', err);
        }
    }

    function isTypingInInput(target) {
        if (!target) return false;
        const tag = target.tagName;
        if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') {
            return true;
        }
        if (target.isContentEditable) {
            return true;
        }
        return Boolean(target.closest('#chat-container, #search-bar-slot'));
    }

    function isInspectKey(event) {
        if (!event || !event.key) return false;
        const k = event.key.toLowerCase();
        // Υποστήριξη και για αγγλικό 'i' και για ελληνικό 'ι'
        return k === 'i' || k === 'ι' || event.code === 'KeyI';
    }

    function setFeedback(element, message, isError = false) {
        if (!element) return;
        element.textContent = message;
        element.classList.toggle('error', isError);
    }

    function buildInventoryItem(exhibit, clue, index) {
        return {
            id: clue.id || clue.clueId || `${exhibit.id}-clue-${index + 1}`,
            title: clue.title || exhibit.name || exhibit.label || 'Στοιχείο',
            description: clue.description || clue.text || '',
            shared: false
        };
    }

    async function handleAddToInventory(clue, feedbackEl) {
        try {
            if (window.InventoryActions && typeof window.InventoryActions.addToInventory === 'function') {
                await window.InventoryActions.addToInventory(clue);
            } else {
                const res = await fetch('/api/inventory/add', {
                    method: 'POST',
                    headers: getAuthHeaders(),
                    body: JSON.stringify(clue)
                });
                if (!res.ok) {
                    throw new Error('Δεν ήταν δυνατή η προσθήκη στο Inventory.');
                }
            }
            setFeedback(feedbackEl, '✔ Το στοιχείο προστέθηκε στο προσωπικό σου Inventory!', false);
        } catch (err) {
            setFeedback(feedbackEl, err.message || 'Σφάλμα κατά την προσθήκη στο Inventory.', true);
        }
    }

    async function handleAddToJournal(clue, feedbackEl) {
        try {
            if (window.InventoryActions && typeof window.InventoryActions.addToJournal === 'function') {
                await window.InventoryActions.addToJournal(clue);
            } else {
                const res = await fetch('/api/journal/add', {
                    method: 'POST',
                    headers: getAuthHeaders(),
                    body: JSON.stringify(clue)
                });
                if (!res.ok) {
                    throw new Error('Δεν ήταν δυνατή η προσθήκη στο Κοινό Ημερολόγιο.');
                }
            }
            setFeedback(feedbackEl, '✔ Το στοιχείο καταχωρήθηκε στο Κοινό Ημερολόγιο!', false);
        } catch (err) {
            setFeedback(feedbackEl, err.message || 'Σφάλμα κατά την καταχώρηση στο Ημερολόγιο.', true);
        }
    }

    async function copyTextToClipboard(text) {
        if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
            try {
                await navigator.clipboard.writeText(text);
                return true;
            } catch (_) {
                // fallback παρακάτω
            }
        }
        const tempInput = document.createElement('textarea');
        tempInput.value = text;
        tempInput.style.position = 'fixed';
        tempInput.style.opacity = '0';
        document.body.appendChild(tempInput);
        tempInput.focus();
        tempInput.select();
        let ok = false;
        try {
            ok = document.execCommand('copy');
        } catch (_) {
            ok = false;
        }
        document.body.removeChild(tempInput);
        return ok;
    }

    function closeModal() {
        if (activeQrObserver) {
            activeQrObserver.disconnect();
            activeQrObserver = null;
        }
        const root = document.getElementById('modals-root');
        if (root) {
            const existing = root.querySelector('.exhibit-modal-backdrop');
            if (existing) existing.remove();
        }
        activeExhibitId = null;
    }

    function areDenonLasersActive() {
        if (getCurrentRoomId() !== 3) return false;
        return !(window.denonLasersDisabled === true || denonLasersDisabled === true);
    }

    function renderLaserWarningModal() {
        const root = document.getElementById('modals-root');
        if (!root) return;

        closeModal();
        activeExhibitId = 'denon-laser-warning';

        const backdrop = document.createElement('div');
        backdrop.className = 'exhibit-modal-backdrop';
        backdrop.setAttribute('role', 'dialog');
        backdrop.setAttribute('aria-modal', 'true');
        backdrop.addEventListener('click', (e) => {
            if (e.target === backdrop) closeModal();
        });

        const card = document.createElement('div');
        card.className = 'exhibit-modal-card denon-laser-warning-card state-locked';

        const header = document.createElement('div');
        header.className = 'exhibit-modal-header';

        const titleWrap = document.createElement('div');
        const badgesRow = document.createElement('div');
        badgesRow.className = 'exhibit-badges-row';

        const badge = document.createElement('span');
        badge.className = 'exhibit-category-badge';
        badge.textContent = 'Πτέρυγα Denon • Σύστημα Ασφαλείας';

        const stateBadge = document.createElement('span');
        stateBadge.className = 'exhibit-state-badge state-locked';
        stateBadge.textContent = '🔒 ΚΛΕΙΔΩΜΕΝΟ — Λέιζερ Ενεργά';

        badgesRow.appendChild(badge);
        badgesRow.appendChild(stateBadge);

        const title = document.createElement('h2');
        title.className = 'exhibit-modal-title';
        title.textContent = 'Ενεργό Πλέγμα Θερμικών Λέιζερ';

        titleWrap.appendChild(badgesRow);
        titleWrap.appendChild(title);

        const closeBtn = document.createElement('button');
        closeBtn.type = 'button';
        closeBtn.className = 'exhibit-close-btn';
        closeBtn.setAttribute('aria-label', 'Κλείσιμο');
        closeBtn.textContent = '✕';
        closeBtn.addEventListener('click', closeModal);

        header.appendChild(titleWrap);
        header.appendChild(closeBtn);

        const warningPanel = document.createElement('div');
        warningPanel.className = 'denon-laser-warning-panel';

        const warningText = document.createElement('p');
        warningText.className = 'denon-laser-warning-text';
        warningText.textContent =
            '🚨 Η πρόσβαση στην προθήκη εμποδίζεται από το ενεργό πλέγμα υπέρυθρων λέιζερ.';

        const warningHint = document.createElement('p');
        warningHint.className = 'denon-laser-warning-hint';
        warningHint.textContent =
            'Ρυθμίστε πρώτα τον Θερμοστάτη της αίθουσας για να απενεργοποιήσετε το πλέγμα και επιστρέψτε για έλεγχο της σφραγίδας QR.';

        warningPanel.appendChild(warningText);
        warningPanel.appendChild(warningHint);

        card.appendChild(header);
        card.appendChild(warningPanel);
        backdrop.appendChild(card);
        root.appendChild(backdrop);
    }

    function renderModal(exhibit) {
        const root = document.getElementById('modals-root');
        if (!root || !exhibit) return;

        closeModal();
        activeExhibitId = exhibit.id;

        const roomId = getCurrentRoomId();
        const isDenon = roomId === 3;
        const isSully = roomId === 2;

        const backdrop = document.createElement('div');
        backdrop.className = 'exhibit-modal-backdrop';
        backdrop.setAttribute('role', 'dialog');
        backdrop.setAttribute('aria-modal', 'true');

        backdrop.addEventListener('click', (e) => {
            if (e.target === backdrop) closeModal();
        });

        const card = document.createElement('div');
        card.className = 'exhibit-modal-card';

        // Header
        const header = document.createElement('div');
        header.className = 'exhibit-modal-header';

        const titleWrap = document.createElement('div');
        const badgesRow = document.createElement('div');
        badgesRow.className = 'exhibit-badges-row';

        const badge = document.createElement('span');
        badge.className = 'exhibit-category-badge';
        badge.textContent = exhibit.category || 'Έκθεμα Μουσείου';
        badgesRow.appendChild(badge);

        let denonStateBadge = null;
        if (isDenon) {
            denonStateBadge = document.createElement('span');
            denonStateBadge.className = 'exhibit-state-badge';
            badgesRow.appendChild(denonStateBadge);
            applyDenonStateToModal(card, denonStateBadge, getDenonExhibitState(exhibit.id));
        }

        const title = document.createElement('h2');
        title.className = 'exhibit-modal-title';
        title.textContent = exhibit.name || exhibit.label;

        titleWrap.appendChild(badgesRow);
        titleWrap.appendChild(title);

        const closeBtn = document.createElement('button');
        closeBtn.type = 'button';
        closeBtn.className = 'exhibit-close-btn';
        closeBtn.setAttribute('aria-label', 'Κλείσιμο');
        closeBtn.textContent = '✕';
        closeBtn.addEventListener('click', closeModal);

        header.appendChild(titleWrap);
        header.appendChild(closeBtn);
        card.appendChild(header);

        // Εικόνα + Βασικά Πεδία (Όνομα εκθέματος, Καλλιτέχνης, Περίοδος)
        const bodyGrid = document.createElement('div');
        bodyGrid.className = 'exhibit-body-grid';

        const imgBox = document.createElement('div');
        imgBox.className = 'exhibit-image-box';

        if (exhibit.imageUrl) {
            const img = document.createElement('img');
            img.src = exhibit.imageUrl;
            img.alt = exhibit.name || exhibit.label;
            img.onerror = () => {
                img.remove();
                const fallback = document.createElement('div');
                fallback.className = 'exhibit-image-fallback';
                fallback.textContent = `🖼️ ${exhibit.name || exhibit.label}`;
                imgBox.appendChild(fallback);
            };
            imgBox.appendChild(img);
        } else {
            const fallback = document.createElement('div');
            fallback.className = 'exhibit-image-fallback';
            fallback.textContent = `🖼️ ${exhibit.name || exhibit.label}`;
            imgBox.appendChild(fallback);
        }

        const metaList = document.createElement('div');
        metaList.className = 'exhibit-meta-list';

        const dateLabel = isSully ? 'Περίοδος Δημιουργίας' : 'Ημερομηνία / Περίοδος';
        const dateValue = isSully ? sanitizeSullyDate(exhibit.date) : (exhibit.date || 'Άγνωστη');

        const fields = [
            { label: 'Όνομα Εκθέματος', value: exhibit.name || exhibit.label },
            { label: 'Καλλιτέχνης / Δημιουργός', value: exhibit.artist || 'Άγνωστος' },
            { label: dateLabel, value: dateValue }
        ];

        for (const field of fields) {
            const row = document.createElement('div');
            row.className = 'exhibit-meta-row';

            const lbl = document.createElement('span');
            lbl.className = 'exhibit-meta-label';
            lbl.textContent = field.label;

            const val = document.createElement('span');
            val.className = 'exhibit-meta-value';
            val.textContent = field.value;

            row.appendChild(lbl);
            row.appendChild(val);
            metaList.appendChild(row);
        }

        bodyGrid.appendChild(imgBox);
        bodyGrid.appendChild(metaList);
        card.appendChild(bodyGrid);

        // Περιγραφή
        if (exhibit.description) {
            const desc = document.createElement('p');
            desc.className = 'exhibit-description';
            desc.textContent = exhibit.description;
            card.appendChild(desc);
        }

        // Σημείωση Ασφαλείας
        if (exhibit.securityNote) {
            const note = document.createElement('div');
            note.className = 'exhibit-security-note';
            note.textContent = `🔍 Σημείωση Ασφαλείας: ${exhibit.securityNote}`;
            card.appendChild(note);
        }

        // Κρυπτογραφημένη Σημείωση Επιμελητή (FR) + Κουμπί Αντιγραφής (Δωμάτιο 2)
        if (exhibit.curatorNote) {
            const curatorBox = document.createElement('div');
            curatorBox.className = 'exhibit-curator-note';

            const curatorHeader = document.createElement('div');
            curatorHeader.className = 'exhibit-curator-header';

            const curatorTitle = document.createElement('span');
            curatorTitle.className = 'exhibit-curator-title';
            curatorTitle.textContent = '🔐 Κρυπτογραφημένη Σημείωση Επιμελητή (FR)';

            const copyBtn = document.createElement('button');
            copyBtn.type = 'button';
            copyBtn.className = 'exhibit-btn exhibit-btn-copy';
            copyBtn.textContent = '📋 Αντιγραφή';
            copyBtn.addEventListener('click', async () => {
                const copied = await copyTextToClipboard(exhibit.curatorNote);
                if (copied) {
                    copyBtn.textContent = 'Αντιγράφηκε ✓';
                    copyBtn.classList.add('copied');
                    setTimeout(() => {
                        copyBtn.textContent = '📋 Αντιγραφή';
                        copyBtn.classList.remove('copied');
                    }, 2000);
                }
            });

            curatorHeader.appendChild(curatorTitle);
            curatorHeader.appendChild(copyBtn);

            const curatorText = document.createElement('p');
            curatorText.className = 'exhibit-curator-text';
            curatorText.textContent = `"${exhibit.curatorNote}"`;

            curatorBox.appendChild(curatorHeader);
            curatorBox.appendChild(curatorText);
            card.appendChild(curatorBox);
        }

        // Στοιχεία / Clues με τα 2 κουμπιά
        const clues = Array.isArray(exhibit.clues) ? exhibit.clues : [];
        if (clues.length > 0) {
            const cluesSection = document.createElement('div');
            cluesSection.className = 'exhibit-clues-section';

            const heading = document.createElement('div');
            heading.className = 'exhibit-clues-heading';
            heading.textContent = '📌 Διαθέσιμα Στοιχεία (Clues) για Καταχώρηση:';
            cluesSection.appendChild(heading);

            const feedbackEl = document.createElement('div');
            feedbackEl.className = 'exhibit-feedback';

            clues.forEach((clue, index) => {
                const itemPayload = buildInventoryItem(exhibit, clue, index);

                const clueCard = document.createElement('div');
                clueCard.className = 'exhibit-clue-card';

                const cTitle = document.createElement('div');
                cTitle.className = 'exhibit-clue-title';
                cTitle.textContent = clue.title;

                const cText = document.createElement('div');
                cText.className = 'exhibit-clue-text';
                cText.textContent = clue.text || clue.description || '';

                const actions = document.createElement('div');
                actions.className = 'exhibit-clue-actions';

                const btnInv = document.createElement('button');
                btnInv.type = 'button';
                btnInv.className = 'exhibit-btn exhibit-btn-inventory';
                btnInv.textContent = '🎒 Προσθήκη στο Inventory';
                btnInv.addEventListener('click', () => handleAddToInventory(itemPayload, feedbackEl));

                const btnJournal = document.createElement('button');
                btnJournal.type = 'button';
                btnJournal.className = 'exhibit-btn exhibit-btn-journal';
                btnJournal.textContent = '📜 Προσθήκη στο Κοινό Ημερολόγιο';
                btnJournal.addEventListener('click', () => handleAddToJournal(itemPayload, feedbackEl));

                actions.appendChild(btnInv);
                actions.appendChild(btnJournal);

                clueCard.appendChild(cTitle);
                clueCard.appendChild(cText);
                clueCard.appendChild(actions);
                cluesSection.appendChild(clueCard);
            });

            cluesSection.appendChild(feedbackEl);
            card.appendChild(cluesSection);
        }

        // Ενότητα QR Code Πτέρυγας Denon (μόνο Δωμάτιο 3)
        if (isDenon && exhibit.hasQrCode) {
            const qrContainer = document.createElement('div');
            qrContainer.className = 'denon-qr-slot';

            if (window.DenonQrScanner && typeof window.DenonQrScanner.renderWidget === 'function') {
                window.DenonQrScanner.renderWidget(qrContainer, exhibit);
                observeQrResultForState(qrContainer, exhibit.id, card, denonStateBadge);
            } else if (exhibit.qrPayload) {
                const fallbackWrap = document.createElement('div');
                fallbackWrap.className = 'denon-qr-fallback';

                const qrHeading = document.createElement('div');
                qrHeading.className = 'denon-qr-fallback-title';
                qrHeading.textContent = '📱 Σήμανση Ασφαλείας QR (Πτέρυγα Denon)';

                const qrImg = document.createElement('img');
                qrImg.className = 'denon-qr-fallback-img';
                qrImg.alt = `QR Code — ${exhibit.name || exhibit.label}`;
                qrImg.src = `https://api.qrserver.com/v1/create-qr-code/?size=160x160&data=${encodeURIComponent(exhibit.qrPayload)}`;

                const qrHint = document.createElement('p');
                qrHint.className = 'denon-qr-fallback-hint';
                qrHint.textContent = 'Σκανάρετε το QR code της προθήκης για αποκρυπτογράφηση.';

                fallbackWrap.appendChild(qrHeading);
                fallbackWrap.appendChild(qrImg);
                fallbackWrap.appendChild(qrHint);
                qrContainer.appendChild(fallbackWrap);
            }

            card.appendChild(qrContainer);
        }

        backdrop.appendChild(card);
        root.appendChild(backdrop);
    }

    async function inspectNearbyExhibit() {
        if (typeof getNearbyExhibit !== 'function') return;

        const nearby = getNearbyExhibit();
        if (!nearby) return;

        if (areDenonLasersActive()) {
            renderLaserWarningModal();
            return;
        }

        if (!isLoaded) {
            await loadExhibitsFromApi();
        }

        const details = exhibitsById.get(nearby.id);
        if (details) {
            renderModal(details);
        }
    }

    function initKeyListener() {
        window.addEventListener('keydown', (event) => {
            if (event.key === 'Escape' && activeExhibitId) {
                closeModal();
                return;
            }

            if (!isInspectKey(event) || event.repeat) return;
            if (isTypingInInput(event.target)) return;

            if (activeExhibitId) {
                event.preventDefault();
                closeModal();
                return;
            }

            if (
                (typeof isPanicSequenceRunning !== 'undefined' && isPanicSequenceRunning) ||
                (typeof isIntroAutoWalking !== 'undefined' && isIntroAutoWalking)
            ) {
                return;
            }

            if (typeof getNearbyExhibit === 'function' && getNearbyExhibit()) {
                event.preventDefault();
                inspectNearbyExhibit();
            }
        });
    }

    function init() {
        loadExhibitsFromApi();
        initKeyListener();
        window.addEventListener('lasers:disabled', () => {
            denonLasersDisabled = true;
            window.denonLasersDisabled = true;
            if (activeExhibitId === 'denon-laser-warning') {
                closeModal();
            }
        });
    }

    return {
        init,
        loadExhibitsFromApi,
        inspectNearbyExhibit,
        closeModal,
        isTypingInInput
    };
})();

if (typeof window !== 'undefined') {
    window.ExhibitInspector = ExhibitInspector;
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', () => ExhibitInspector.init());
    } else {
        ExhibitInspector.init();
    }
}

if (typeof module !== 'undefined' && module.exports) {
    module.exports = { ExhibitInspector };
}