const gameSocket = (() => {
    let ws = null;
    let lastSocketUrl = null;
    let intentionalClose = false;
    let reconnectAttempts = 0;
    let reconnectTimer = null;

    function readAuthValue(keys, fallback = '') {
        const keyList = Array.isArray(keys) ? keys : [keys];
        const primaryKey = keyList[0];

        for (const k of keyList){
            const val = sessionStorage.getItem(k);
            if (val !== null && val !== '') return val;
        }
        for (const k of keyList){
            const val = localStorage.getItem(k);
            if (val !== null && val !== ''){
                sessionStorage.setItem(primaryKey, val);
                return val;
            }
        }
        return fallback;
    }

    function logToJournal(message) {
        if (window.SharedJournal && typeof window.SharedJournal.appendMessage === 'function') {
            window.SharedJournal.appendMessage(message);
        }
    }

    function updateTeamCollection() {
        const countEl = document.getElementById('collection-count');
        const listEl = document.getElementById('collection-list');

        if (!countEl || !listEl) return;

        const collected = roomConfig.obstacles.filter(
            exhibit => exhibit.collected
        );

        countEl.textContent =
            `${collected.length}/${roomConfig.obstacles.length}`;

        listEl.replaceChildren();

        if (collected.length === 0) {
            const li = document.createElement('li');
            li.className = 'empty-msg';
            li.textContent = 'Κανένα έκθεμα ακόμα...';
            listEl.appendChild(li);
            return;
        }

        for (const exhibit of collected) {
            const li = document.createElement('li');
            li.textContent = `💎 ${exhibit.label}`;
            listEl.appendChild(li);
        }
    }

    function emit(type, payload) {
        if (!ws || ws.readyState !== WebSocket.OPEN) {
            return false;
        }

        ws.send(JSON.stringify({ type, ...payload }));
        return true;
    }

    function sendMove(state) {
        return emit('move', {
            x: state.x,
            y: state.y,
            direction: state.direction
        });
    }

    function sendExhibitCollected(exhibit) {
        if (!exhibit) return false;

        return emit('collect', {
            exhibitId: exhibit.id
        });
    }

    function sendLeave() {
        intentionalClose = true;
        if(reconnectTimer){
            clearTimeout(reconnectTimer);
            reconnectTimer = null;
        }
        const sent = emit('leave', {});
        if(ws && (ws.readyState === WebSocket.OPEN || ws.readyState === WebSocket.CONNECTING)) {
            ws.close(1000, 'Player left');
        }
        return sent;
    }

    function applyPuzzleState(puzzle) {
        if (!puzzle || !Array.isArray(puzzle.plates)) return;

        roomConfig.coOpPuzzle = {
            ...puzzle,
            plates: puzzle.plates.map(plate => ({ ...plate }))
        };
    }

    function applyExhibitState(exhibit) {
        if (!exhibit) return;

        const local = roomConfig.obstacles.find(
            item => item.id === exhibit.id
        );

        if (!local) return;

        Object.assign(local, exhibit);

        if (
            local.isTarget &&
            local.collected &&
            !roomConfig.alarmTriggered
        ) {
            if (
                typeof triggerAlarmSequence === 'function' &&
                typeof isPanicSequenceRunning !== 'undefined' &&
                !isPanicSequenceRunning
            ) {
                triggerAlarmSequence(local);
            }
        }
    }

    function applyJournalState(entries) {
        if (window.SharedJournal && typeof window.SharedJournal.render === 'function') {
            window.SharedJournal.render(entries);
        }
    }

    function refreshGame() {
        if (typeof renderGame === 'function') {
            renderGame();
        }
    }

    function onServerMessage(data) {
        let msg;

        try {
            msg = typeof data === 'string' ? JSON.parse(data) : data;
        } catch (error) {
            console.error('Μη έγκυρο μήνυμα από τον server:', error);
            return;
        }

        if (!msg || typeof msg !== 'object') return;

        // Event Bus για όλα τα νέα features (Άτομα 2, 4, 5, 6):
        // ΜΗΝ προσθέτετε νέα if εδώ — ακούστε το event με:
        // window.addEventListener('ws:message', (e) => { const msg = e.detail; ... });
        if (typeof window !== 'undefined') {
            window.dispatchEvent(new CustomEvent('ws:message', { detail: msg }));
        }

        if (msg.type === 'welcome') {
            if (!msg.player) return;

            localPlayerId = String(msg.player.id);

            Object.assign(playerState, {
                id: localPlayerId,
                nickname: msg.player.nickname,
                color: msg.player.color,
                x: msg.player.x,
                y: msg.player.y,
                direction: msg.player.direction
            });

            networkPlayers.delete(localPlayerId);
            refreshGame();
            return;
        }

        if (msg.type === 'snapshot') {
            networkPlayers.clear();

            for (const player of msg.players || []) {
                const id = String(player.id);

                if (id !== localPlayerId) {
                    networkPlayers.set(id, {
                        ...player,
                        id,
                        size: 30
                    });
                }
            }

            for (const exhibit of msg.exhibits || []) {
                applyExhibitState(exhibit);
            }

            applyPuzzleState(msg.puzzle);
            applyJournalState(msg.journal);
            updateTeamCollection();
            refreshGame();
            return;
        }

        if (msg.type === 'move') {
            const player = msg.player;

            if (!player) return;

            const id = String(player.id);

            if (id !== localPlayerId) {
                networkPlayers.set(id, {
                    ...player,
                    id,
                    size: 30
                });
            }

            refreshGame();
            return;
        }

        if (msg.type === 'puzzle_state') {
            applyPuzzleState(msg.puzzle);
            refreshGame();
            return;
        }

        if (msg.type === 'exhibit_collected') {
            applyExhibitState(msg.exhibit);
            updateTeamCollection();
            refreshGame();
            return;
        }

        if (msg.type === 'journal_state') {
            applyJournalState(msg.entries);
            return;
        }

        if (msg.type === 'error') {
            console.error(msg.code, msg.message);
        }
    }

    function connect(socketUrl) {
        if (!socketUrl) return;

        lastSocketUrl = socketUrl;
        intentionalClose = false;

        if (
            ws &&
            (
                ws.readyState === WebSocket.OPEN ||
                ws.readyState === WebSocket.CONNECTING
            )
        ) {
            return;
        }

        const storageKeys =
            typeof API_CONFIG !== 'undefined'
                ? API_CONFIG.STORAGE_KEYS
                : {};

        const tokenKey = storageKeys?.TOKEN || 'jwtToken';
        const token = readAuthValue([tokenKey, 'jwtToken']);

        if (!token) {
            console.error('Δεν υπάρχει token. Κάνε ξανά login.');
            return;
        }

        const nickKey = storageKeys?.NICKNAME || 'nickname';
        const nickname = readAuthValue([nickKey, 'nickname', 'username'], 'Player');

        const colorKey = storageKeys?.AVATAR_COLOR || 'avatarColor';
        const profileColor = readAuthValue([colorKey, 'avatarColor']);

        const colorMap = {
            '#38bdf8': 'blue',
            '#f472b6': 'pink',
            '#a78bfa': 'purple',
            '#34d399': 'green',
            '#ef4444': 'red',
            '#facc15': 'yellow'
        };

        const savedColor = (profileColor || '').trim().toLowerCase();

        const color = colorMap[savedColor] ||
            (
                ['blue', 'pink', 'purple', 'green', 'red', 'yellow']
                    .includes(savedColor)
                    ? savedColor
                    : 'blue'
            );
        ws = new WebSocket(socketUrl);

        ws.onopen = () => {

            reconnectAttempts = 0;
            if(reconnectTimer){
                clearTimeout(reconnectTimer);
                reconnectTimer = null;
            }

            ws.send(JSON.stringify({
                type: 'join',
                token,
                nickname,
                color
            }));
        };

        ws.onmessage = event => {
            onServerMessage(event.data);
        };

        ws.onerror = event => {
            console.error('Σφάλμα σύνδεσης παιχνιδιού:', event);
        };

        ws.onclose = event => {
            console.info(
                'Η σύνδεση παιχνιδιού έκλεισε:',
                event.code,
                event.reason
            );
            ws = null;

            if (!intentionalClose && lastSocketUrl && reconnectAttempts < 6) {
                const delay = Math.min(1000 * Math.pow(2, reconnectAttempts), 10000);
                reconnectAttempts += 1;
                reconnectTimer = setTimeout(() => connect(lastSocketUrl), delay);
            }
        };
    }

    return {
        connect,
        emit,
        sendMove,
        sendExhibitCollected,
        sendLeave,
        logToJournal,
        updateTeamCollection,
        onServerMessage
    };
})();

if (typeof window !== 'undefined') {
    const gameWsProtocol =
        window.location.protocol === 'https:' ? 'wss:' : 'ws:';

    gameSocket.connect(
        `${gameWsProtocol}//${window.location.host}/ws/game`
    );
}