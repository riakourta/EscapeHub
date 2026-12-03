(() => {
    const STORAGE_TOKEN_KEY = 'jwtToken';

    let nextRoomUrl = 'room2.html';
    let redirectTriggered = false;
    let lastSolvedIds = new Set();

    const isRoom2 = window.location.pathname.toLowerCase().includes('sully.html')
            || Boolean(document.getElementById('sullyCanvas'));

        if (isRoom2) {
            nextRoomUrl = 'denon.html';
        }

        const DENON_QR_URL = 'https://api.qrserver.com/v1/create-qr-code/?size=160x160&data=Indice%20Sully%3A%20Cherchez%20le%20Scribe%20(1850)%20et%20la%20D%C3%A9esse%20sans%20bras%20(1820)';

        // Θέση πόρτας εξόδου «Προς Πτέρυγα Denon» στον καμβά 800x600 της Sully (δεξί τοίχωμα, συμμετρικά της εισόδου)
        function getDenonDoorRect() {
            if (window.roomConfig && window.roomConfig.exitDoor) {
                return window.roomConfig.exitDoor;
            }
            if (window.sullyExitDoor) {
                return window.sullyExitDoor;
            }
            return { x: 786, y: 245, width: 14, height: 110 };
        }

        // Συγχρονισμός θέσης τοπικού παίκτη στο sully.html (spawn x:115, y:278, όρια [24..776, 24..576])
        const room2PlayerPos = { x: 115, y: 278 };
        const room2Keys = {};

        function isTypingInField(el) {
            if (!el) return false;
            const tag = el.tagName;
            return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || el.isContentEditable;
        }

        function isNearDenonDoor() {
            const door = getDenonDoorRect();
            const doorCenterX = door.x + (door.width || 14) / 2;
            const doorCenterY = door.y + (door.height || 110) / 2;

            const externalPos = (typeof window.getLocalPlayerPosition === 'function' && window.getLocalPlayerPosition())
                || window.localPlayer
                || room2PlayerPos;

            const dx = externalPos.x - doorCenterX;
            const dy = externalPos.y - doorCenterY;
            return Math.hypot(dx, dy) <= 125;
        }

    function getAuthHeaders() {
        const token = localStorage.getItem(STORAGE_TOKEN_KEY);
        const headers = { 'Content-Type': 'application/json' };
        if (token) {
            headers['Authorization'] = `Bearer ${token}`;
        }
        return headers;
    }

    function getModalsRoot() {
        let root = document.getElementById('modals-root');
        if (!root) {
            root = document.createElement('div');
            root.id = 'modals-root';
            document.body.appendChild(root);
        }
        return root;
    }

    async function checkJournalDoorStatus() {
        if (redirectTriggered) return;
        try {
            const puzzlesEndpoint = isRoom2 ? '/api/puzzles?roomId=2' : '/api/puzzles';
             const res = await fetch(puzzlesEndpoint, {
                method: 'GET',
                headers: getAuthHeaders()
            });
            if (!res.ok) return;
            const data = await res.json();

            if (Array.isArray(data.puzzles)) {
                data.puzzles.forEach(p => {
                    if (p.solved && !lastSolvedIds.has(p.id)) {
                        lastSolvedIds.add(p.id);
                        window.dispatchEvent(new CustomEvent('puzzle:solved', {
                            detail: {
                                puzzleId: p.id,
                                doorUnlocked: Boolean(data.doorUnlocked)
                            }
                        }));
                    }
                });
            }

            if (data.nextRoom) {
                nextRoomUrl = data.nextRoom;
            }

            if (data.doorUnlocked) {
                showDoorUnlockedModal(nextRoomUrl);
            }
        } catch (err) {
            // Αγνοούμε προσωρινά σφάλματα δικτύου κατά τον έλεγχο
        }
    }

   function showDoorUnlockedModal(targetRoom) {
           if (redirectTriggered) return;
           redirectTriggered = true;

           const defaultTarget = isRoom2 ? 'denon.html' : 'room2.html';
           const target = targetRoom || defaultTarget;
           const root = getModalsRoot();
           root.innerHTML = '';

           const backdrop = document.createElement('div');
           backdrop.className = 'puzzle-modal-backdrop';

           const card = document.createElement('div');
           card.className = 'puzzle-modal-card door-unlocked-card';

           if (isRoom2 || target === 'denon.html') {
               card.innerHTML = `
                   <h2 class="door-unlocked-title">🔓 Η πόρτα ξεκλείδωσε! Πρόσβαση στην Πτέρυγα Denon...</h2>
                   <p class="door-unlocked-text">
                       Οι δύο χρονολογίες (<strong>1850</strong> &amp; <strong>1820</strong>) καταχωρήθηκαν στο <strong>Κοινό Ημερολόγιο</strong> από δύο διαφορετικούς παίκτες.<br>
                       Μετάβαση στην <strong>Πτέρυγα Denon (Δωμάτιο 3)</strong> σε 2,5 δευτερόλεπτα...
                   </p>
                   <button type="button" class="door-proceed-btn">Μετάβαση στην Πτέρυγα Denon →</button>
               `;
           } else {
               card.innerHTML = `
                   <h2 class="door-unlocked-title">🚪 Η πόρτα ξεκλείδωσε!</h2>
                   <p class="door-unlocked-text">
                       Οι δύο κωδικοί καταχωρήθηκαν στο <strong>Κοινό Ημερολόγιο</strong> από δύο διαφορετικούς παίκτες.<br>
                       Η έξοδος <strong>«Προς Πτέρυγα Sully»</strong> άνοιξε. Μετάβαση στο Δωμάτιο 2 σε 3 δευτερόλεπτα...
                   </p>
                   <button type="button" class="door-proceed-btn">Μετάβαση τώρα →</button>
               `;
           }

           const goNext = () => {
               window.location.href = target;
           };

           card.querySelector('.door-proceed-btn').addEventListener('click', goNext);
           backdrop.appendChild(card);
           root.appendChild(backdrop);

           setTimeout(goNext, isRoom2 ? 2500 : 3000);
       }

    function showDenonDoorQrModal() {
            if (redirectTriggered) return;
            const root = getModalsRoot();
            root.innerHTML = '';

            const backdrop = document.createElement('div');
            backdrop.className = 'puzzle-modal-backdrop';

            const card = document.createElement('div');
            card.className = 'puzzle-modal-card denon-door-card';
            card.innerHTML = `
                <div class="puzzle-modal-header">
                    <h2>🔒 Κλειδωμένη Θύρα — Προς Πτέρυγα Denon</h2>
                    <button type="button" class="puzzle-close-btn" aria-label="Κλείσιμο">✕</button>
                </div>
                <p class="puzzle-item-desc">
                    Η θύρα ασφαλείας απαιτεί <strong>2 διαφορετικούς παίκτες</strong> να καταχωρίσουν χειρόγραφα στις
                    <em>Προσωπικές Σημειώσεις</em> τους και να κοινοποιήσουν στο <strong>Κοινό Ημερολόγιο</strong>
                    τις δύο χρονολογίες ανακάλυψης των εκθεμάτων.
                </p>
                <div class="denon-qr-wrapper">
                    <img
                        src="${DENON_QR_URL}"
                        alt="QR Hint Denon"
                        class="denon-qr-img"
                        onerror="this.style.display='none'; this.nextElementSibling.style.display='block';"
                    />
                    <div class="denon-qr-fallback" style="display:none;">
                        <strong>⚠️ Εκτός σύνδεσης — Κρυπτογραφημένο Hint:</strong><br>
                        <em>Indice Sully : Cherchez le Scribe (1850) et la Déesse sans bras (1820)</em>
                    </div>
                </div>
                <p class="denon-door-hint-note">
                    📱 Σκάναρε το QR Code με το κινητό σου για το γαλλικό στοιχείο του επιμελητή.
                </p>
            `;

            const closeModal = () => {
                root.innerHTML = '';
            };

            card.querySelector('.puzzle-close-btn').addEventListener('click', closeModal);
            backdrop.addEventListener('click', (ev) => {
                if (ev.target === backdrop) closeModal();
            });

            backdrop.appendChild(card);
            root.appendChild(backdrop);
        }

        window.addEventListener('ws:message', (e) => {
            const msg = e.detail;
            if (!msg || !msg.type) return;
            const normalizedType = String(msg.type).toUpperCase();
            if (normalizedType === 'DOOR_UNLOCKED') {
                const target = msg.nextRoom || (msg.payload && msg.payload.nextRoom) || (isRoom2 ? 'denon.html' : 'room2.html');
                showDoorUnlockedModal(target);
            } else if (
                normalizedType === 'JOURNAL_UPDATED'
                || normalizedType === 'CLUE_ADDED'
                || normalizedType === 'JOURNAL_STATE'
            ) {
                checkJournalDoorStatus();
            }
        });

        document.addEventListener('DOMContentLoaded', () => {
            checkJournalDoorStatus();
            setInterval(checkJournalDoorStatus, isRoom2 ? 3000 : 1500);

            if (isRoom2) {
                window.addEventListener('keydown', (e) => {
                    if (isTypingInField(e.target) || isTypingInField(document.activeElement)) {
                        return;
                    }
                    const k = e.key.toLowerCase();
                    room2Keys[k] = true;

                    if (k === 'e' || k === 'i' || e.code === 'KeyE' || e.code === 'KeyI') {
                        if (isNearDenonDoor()) {
                            e.preventDefault();
                            showDenonDoorQrModal();
                        }
                    } else if (k === 'escape') {
                        const root = document.getElementById('modals-root');
                        if (root && root.querySelector('.denon-door-card')) {
                            root.innerHTML = '';
                        }
                    }
                });

                window.addEventListener('keyup', (e) => {
                    room2Keys[e.key.toLowerCase()] = false;
                });

                function trackRoom2Player() {
                    let dx = 0;
                    let dy = 0;
                    if (room2Keys['w'] || room2Keys['arrowup']) dy -= 3.0;
                    if (room2Keys['s'] || room2Keys['arrowdown']) dy += 3.0;
                    if (room2Keys['a'] || room2Keys['arrowleft']) dx -= 3.0;
                    if (room2Keys['d'] || room2Keys['arrowright']) dx += 3.0;

                    if (dx !== 0 || dy !== 0) {
                        if (dx !== 0 && dy !== 0) {
                            dx *= 0.7071;
                            dy *= 0.7071;
                        }
                        room2PlayerPos.x = Math.max(24, Math.min(776, room2PlayerPos.x + dx));
                        room2PlayerPos.y = Math.max(24, Math.min(576, room2PlayerPos.y + dy));
                    }
                    requestAnimationFrame(trackRoom2Player);
                }
                requestAnimationFrame(trackRoom2Player);
            }
        });

    window.addEventListener('ws:message', (e) => {
        const msg = e.detail;
        if (!msg || !msg.type) return;
        const normalizedType = String(msg.type).toUpperCase();
        if (normalizedType === 'DOOR_UNLOCKED') {
            const target = msg.nextRoom || (msg.payload && msg.payload.nextRoom) || 'room2.html';
            showDoorUnlockedModal(target);
        } else if (normalizedType === 'JOURNAL_UPDATED' || normalizedType === 'CLUE_ADDED') {
            checkJournalDoorStatus();
        }
    });

    document.addEventListener('DOMContentLoaded', () => {
        checkJournalDoorStatus();
        setInterval(checkJournalDoorStatus, 1500);
    });
})();