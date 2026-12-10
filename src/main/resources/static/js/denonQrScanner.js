(() => {
    const QR_DEFINITIONS = {
        mona_lisa: {
            canonicalId: 'mona_lisa',
            title: 'Μόνα Λίζα (La Joconde)',
            qrPayload: 'DENON-QR-01 | La Joconde (1911) - Κλοπή από το Λούβρο: 1911',
            roleHint: 'Χρησιμοποίησε το έτος 1911 στον υπολογισμό του αθροίσματος κλοπών (Μόνα Λίζα + Στέψη).'
        },
        coronation_napoleon: {
            canonicalId: 'coronation_napoleon',
            title: 'Η Στέψη του Ναπολέοντα (Le Sacre de Napoléon)',
            qrPayload: 'DENON-QR-02 | Le Sacre de Napoléon (1804) - Στέψη & Ξίφος Joyeuse: 1804',
            roleHint: 'Χρησιμοποίησε το έτος 1804 στον υπολογισμό του αθροίσματος κλοπών (Μόνα Λίζα + Στέψη).'
        },
        winged_victory: {
            canonicalId: 'winged_victory',
            title: 'Νίκη της Σαμοθράκης (Winged Victory)',
            qrPayload: 'DENON-QR-03 | Winged Victory (1863) - Κωδικός Σίγασης Συναγερμού: 1863',
            roleHint: 'Αυτός είναι ο Κωδικός Σίγασης Συναγερμού (1863) για τον 1ο παίκτη στο Κοινό Ημερολόγιο.'
        },
        wedding_cana: {
            canonicalId: 'wedding_cana',
            title: 'Ο Γάμος εν Κανά',
            qrPayload: 'DENON-DECOY | Παγίδα αντιπερισπασμού: Κανένας κωδικός ασφαλείας εδώ.',
            roleHint: ''
        },
        raft_medusa: {
            canonicalId: 'raft_medusa',
            title: 'Η Σχεδία της Μέδουσας',
            qrPayload: 'DENON-DECOY | Παγίδα αντιπερισπασμού: Ψεύτικο ίχνος.',
            roleHint: ''
        }
    };

    const ALIAS_MAP = {
        'mona_lisa': 'mona_lisa',
        'mona-lisa': 'mona_lisa',
        'denon-mona-lisa': 'mona_lisa',
        'denon_mona_lisa': 'mona_lisa',
        'la joconde': 'mona_lisa',
        'μονα λιζα': 'mona_lisa',
        'η μονα λιζα': 'mona_lisa',

        'coronation_napoleon': 'coronation_napoleon',
        'coronation-napoleon': 'coronation_napoleon',
        'denon-coronation': 'coronation_napoleon',
        'denon_coronation': 'coronation_napoleon',
        'denon-napoleon': 'coronation_napoleon',
        'le sacre de napoleon': 'coronation_napoleon',
        'η στεψη του ναπολεοντα': 'coronation_napoleon',
        'στεψη του ναπολεοντα': 'coronation_napoleon',

        'winged_victory': 'winged_victory',
        'winged-victory': 'winged_victory',
        'denon-victory': 'winged_victory',
        'denon_victory': 'winged_victory',
        'denon-winged-victory': 'winged_victory',
        'nike of samothrace': 'winged_victory',
        'νικη της σαμοθρακης': 'winged_victory',
        'η νικη της σαμοθρακης': 'winged_victory',

        'wedding_cana': 'wedding_cana',
        'wedding-cana': 'wedding_cana',
        'denon-wedding': 'wedding_cana',
        'denon_wedding': 'wedding_cana',
        'denon-cana': 'wedding_cana',
        'ο γαμος εν κανα': 'wedding_cana',
        'γαμος εν κανα': 'wedding_cana',

        'raft_medusa': 'raft_medusa',
        'raft-medusa': 'raft_medusa',
        'denon-medusa': 'raft_medusa',
        'denon_medusa': 'raft_medusa',
        'denon-raft': 'raft_medusa',
        'η σχεδια της μεδουσας': 'raft_medusa',
        'σχεδια της μεδουσας': 'raft_medusa'
    };

    let lastKnownStatus = {
        scannedIds: [],
        foundCount: 0,
        totalRequired: 3,
        allFound: false
    };
    let allFoundEventDispatched = false;

    function normalizeText(value) {
        return String(value || '')
            .normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '')
            .toLowerCase()
            .replace(/[^a-z0-9α-ω_-]+/g, ' ')
            .trim();
    }

    function resolveExhibitDefinition(exhibit) {
        if (!exhibit) return null;
        const candidates = typeof exhibit === 'string'
            ? [exhibit]
            : [exhibit.id, exhibit.exhibitId, exhibit.title, exhibit.label, exhibit.name];

        for (const candidate of candidates) {
            if (!candidate) continue;
            const norm = normalizeText(candidate);
            if (ALIAS_MAP[norm]) {
                return QR_DEFINITIONS[ALIAS_MAP[norm]];
            }
            const stripped = norm.replace(/^denon[-_\s]+/, '');
            if (ALIAS_MAP[stripped]) {
                return QR_DEFINITIONS[ALIAS_MAP[stripped]];
            }
            for (const [alias, canonical] of Object.entries(ALIAS_MAP)) {
                if (alias.length >= 6 && norm.includes(alias)) {
                    return QR_DEFINITIONS[canonical];
                }
            }
        }
        return null;
    }

    function getAuthHeaders() {
        const tokenKey = (typeof API_CONFIG !== 'undefined' && API_CONFIG.STORAGE_KEYS && API_CONFIG.STORAGE_KEYS.TOKEN)
            ? API_CONFIG.STORAGE_KEYS.TOKEN
            : 'jwtToken';
        const token = localStorage.getItem(tokenKey);
        const headers = { 'Content-Type': 'application/json' };
        if (token) {
            headers['Authorization'] = `Bearer ${token}`;
        }
        return headers;
    }

    function updateAllProgressBadges(status) {
        if (!status) return;
        const count = Number(status.foundCount || 0);
        const total = Number(status.totalRequired || 3);
        const complete = Boolean(status.allFound);

        document.querySelectorAll('.denon-qr-progress-badge').forEach(badge => {
            badge.textContent = `Βρέθηκαν: ${count}/${total}`;
            badge.classList.toggle('is-complete', complete);
        });
    }

    function handleStatusUpdate(status) {
        if (!status || typeof status !== 'object') return;
        lastKnownStatus = {
            scannedIds: Array.isArray(status.scannedIds) ? status.scannedIds : [],
            foundCount: Number(status.foundCount || 0),
            totalRequired: Number(status.totalRequired || 3),
            allFound: Boolean(status.allFound)
        };

        updateAllProgressBadges(lastKnownStatus);

        if (lastKnownStatus.allFound && !allFoundEventDispatched) {
            allFoundEventDispatched = true;
            window.dispatchEvent(new CustomEvent('qr:all-found', {
                detail: {
                    allFound: true,
                    foundCount: lastKnownStatus.foundCount || 3
                }
            }));
        } else if (!lastKnownStatus.allFound) {
            allFoundEventDispatched = false;
        }
    }

    async function fetchStatus() {
        try {
            const response = await fetch('/api/qr/denon/status', {
                method: 'GET',
                headers: getAuthHeaders()
            });
            if (!response.ok) return null;
            const data = await response.json();
            handleStatusUpdate(data);
            return data;
        } catch (err) {
            return null;
        }
    }

    async function scanExhibit(exhibitId) {
        const response = await fetch('/api/qr/denon/scan', {
            method: 'POST',
            headers: getAuthHeaders(),
            body: JSON.stringify({ exhibitId })
        });
        const data = await response.json().catch(() => null);
        if (!response.ok) {
            const errorMsg = (data && (data.error || data.message)) || `HTTP ${response.status}`;
            throw new Error(errorMsg);
        }
        handleStatusUpdate(data);
        return data;
    }

    function renderScanResult(resultBox, data, def) {
        resultBox.className = 'denon-qr-result is-visible';
        resultBox.replaceChildren();

        if (data.valid && !data.isDecoy) {
            resultBox.classList.add('denon-qr-result--valid');

            if (data.revealedYear) {
                const yearPill = document.createElement('div');
                yearPill.className = 'denon-qr-year-pill';
                yearPill.textContent = `✓ Κωδικός Έτους: ${data.revealedYear}`;
                resultBox.appendChild(yearPill);
            }

            const msgEl = document.createElement('div');
            msgEl.textContent = data.message || '';
            resultBox.appendChild(msgEl);

            const roleText = (def && def.roleHint) ? ` ${def.roleHint}` : '';
            const metaEl = document.createElement('div');
            metaEl.className = 'denon-qr-result-meta';
            metaEl.textContent = `Πρόοδος Ομάδας: Βρέθηκαν ${data.foundCount}/${data.totalRequired} QR Codes.${roleText}`;
            resultBox.appendChild(metaEl);
        } else {
            resultBox.classList.add('denon-qr-result--decoy');
            const msgEl = document.createElement('div');
            msgEl.textContent = data.message || '⚠️ Παγίδα αντιπερισπασμού: Δεν υπάρχει έγκυρος κωδικός.';
            resultBox.appendChild(msgEl);
        }
    }

    function renderWidget(containerEl, exhibit) {
        if (!containerEl) return null;

        const def = resolveExhibitDefinition(exhibit);
        if (!def) return null;

        const existing = containerEl.querySelector('.denon-qr-card');
        if (existing) {
            existing.remove();
        }

        const card = document.createElement('section');
        card.className = 'denon-qr-card';
        card.dataset.exhibitId = def.canonicalId;

        const header = document.createElement('div');
        header.className = 'denon-qr-header';

        const title = document.createElement('h4');
        title.className = 'denon-qr-title';
        title.textContent = '📲 Κρυπτογραφημένο QR Προθήκης';

        const badge = document.createElement('span');
        badge.className = 'denon-qr-progress-badge';
        badge.textContent = `Βρέθηκαν: ${lastKnownStatus.foundCount}/${lastKnownStatus.totalRequired}`;
        if (lastKnownStatus.allFound) {
            badge.classList.add('is-complete');
        }

        header.append(title, badge);

        const body = document.createElement('div');
        body.className = 'denon-qr-body';

        const qrBox = document.createElement('div');
        qrBox.className = 'denon-qr-code-box';

        const qrImg = document.createElement('img');
        qrImg.alt = `QR Code - ${def.title}`;
        qrImg.width = 160;
        qrImg.height = 160;
        qrImg.src = `https://api.qrserver.com/v1/create-qr-code/?size=160x160&data=${encodeURIComponent(def.qrPayload)}`;

        qrImg.onerror = () => {
            qrBox.replaceChildren();
            const fallback = document.createElement('div');
            fallback.className = 'denon-qr-fallback';
            const fbTitle = document.createElement('strong');
            fbTitle.textContent = 'QR Κωδικός Προθήκης';
            const fbCode = document.createElement('span');
            fbCode.textContent = def.qrPayload;
            fallback.append(fbTitle, fbCode);
            qrBox.appendChild(fallback);
        };

        qrBox.appendChild(qrImg);

        const actions = document.createElement('div');
        actions.className = 'denon-qr-actions';

        const hint = document.createElement('p');
        hint.className = 'denon-qr-hint';
        hint.textContent = 'Σκάναρε το QR με την κάμερα του κινητού σου ή πάτησε αποκρυπτογράφηση για να ελέγξεις τον κωδικό της προθήκης.';

        const scanBtn = document.createElement('button');
        scanBtn.type = 'button';
        scanBtn.className = 'denon-qr-scan-btn';
        scanBtn.textContent = '🔍 Αποκρυπτογράφηση / Καταχώριση QR';

        const resultBox = document.createElement('div');
        resultBox.className = 'denon-qr-result';

        scanBtn.addEventListener('click', async () => {
            scanBtn.disabled = true;
            const originalLabel = scanBtn.textContent;
            scanBtn.textContent = '⏳ Αποκρυπτογράφηση...';
            try {
                const res = await scanExhibit(def.canonicalId);
                renderScanResult(resultBox, res, def);
            } catch (err) {
                resultBox.className = 'denon-qr-result is-visible denon-qr-result--error';
                resultBox.textContent = `Αποτυχία ελέγχου QR: ${err.message}`;
            } finally {
                scanBtn.disabled = false;
                scanBtn.textContent = originalLabel;
            }
        });

        actions.append(hint, scanBtn);
        body.append(qrBox, actions);
        card.append(header, body, resultBox);
        containerEl.appendChild(card);

        if (lastKnownStatus.scannedIds.includes(def.canonicalId)) {
            scanExhibit(def.canonicalId)
                .then(res => renderScanResult(resultBox, res, def))
                .catch(() => {});
        }

        return card;
    }

    function isDenonPage() {
        const path = (window.location && window.location.pathname) ? window.location.pathname.toLowerCase() : '';
        const roomId = window.CURRENT_ROOM_ID || (document.body && document.body.dataset ? document.body.dataset.roomId : '');
        return path.includes('denon') || String(roomId) === '3';
    }

    function setupModalObserver() {
        if (!isDenonPage()) return;

        const tryAttachToModal = () => {
            const modalsRoot = document.getElementById('modals-root');
            if (!modalsRoot || modalsRoot.querySelector('.denon-qr-card')) return;

            const modalCard = modalsRoot.querySelector('.exhibit-modal-card, .exhibit-modal-body, .modal-box') || modalsRoot.firstElementChild;
            if (!modalCard) return;

            const def = resolveExhibitDefinition(modalCard.textContent);
            if (def) {
                renderWidget(modalCard, def.canonicalId);
            }
        };

        const observer = new MutationObserver(() => {
            tryAttachToModal();
        });

        const attach = () => {
            const modalsRoot = document.getElementById('modals-root');
            if (modalsRoot) {
                observer.observe(modalsRoot, { childList: true, subtree: true });
            }
            fetchStatus();
            setInterval(fetchStatus, 3000);
        };

        if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', attach);
        } else {
            attach();
        }
    }

    window.DenonQrScanner = {
        renderWidget,
        scanExhibit,
        fetchStatus,
        getStatus: () => ({ ...lastKnownStatus })
    };

    setupModalObserver();
})();